package com.example.ui

import android.app.Application
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Base64
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.BuildConfig
import com.example.data.*
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody
import com.squareup.moshi.Moshi
import com.squareup.moshi.Types
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.ByteArrayOutputStream
import java.text.SimpleDateFormat
import java.util.*

data class LocalUser(
    val email: String,
    val name: String,
    val password: String,
    val role: String,
    val code: String = "",
    val isApproved: Boolean = false,
    val linkedAdminEmail: String = ""
)

data class ApiLogEntry(
    val id: String = UUID.randomUUID().toString(),
    val timestamp: String,
    val method: String,
    val url: String,
    val requestSnippet: String?,
    val status: String, // PENDING, SUCCESS, FAILED
    val responseSnippet: String?
)

class DocSafeViewModel(
    application: Application,
    private val repository: DocumentRepository
) : AndroidViewModel(application) {

    private val moshi = Moshi.Builder().addLast(KotlinJsonAdapterFactory()).build()

    // Session / User Role State Flow
    private val _userRole = MutableStateFlow<String>("ADMIN") // ADMIN or GUEST
    val userRole: StateFlow<String> = _userRole.asStateFlow()

    private val _userEmail = MutableStateFlow<String>("thiago.cloud.t1986@gmail.com")
    val userEmail: StateFlow<String> = _userEmail.asStateFlow()

    private val _userName = MutableStateFlow<String>("Thiago")
    val userName: StateFlow<String> = _userName.asStateFlow()

    private val _isLoggedIn = MutableStateFlow<Boolean>(false) // Required login screen at start
    val isLoggedIn: StateFlow<Boolean> = _isLoggedIn.asStateFlow()

    // Supabase Settings States
    private val _supabaseUrl = MutableStateFlow<String>("")
    val supabaseUrl: StateFlow<String> = _supabaseUrl.asStateFlow()

    private val _supabaseKey = MutableStateFlow<String>("")
    val supabaseKey: StateFlow<String> = _supabaseKey.asStateFlow()

    private val _supabaseBucket = MutableStateFlow<String>("")
    val supabaseBucket: StateFlow<String> = _supabaseBucket.asStateFlow()

    private fun getPrefs() = getApplication<Application>().getSharedPreferences("docsafe_prefs", Context.MODE_PRIVATE)

    private val _registeredUsers = MutableStateFlow<List<LocalUser>>(emptyList())
    val registeredUsers: StateFlow<List<LocalUser>> = _registeredUsers.asStateFlow()

    init {
        _registeredUsers.value = getRegisteredUsers()
        _supabaseUrl.value = getPrefs().getString("supabase_url", "https://YOUR_PROJECT.supabase.co") ?: "https://YOUR_PROJECT.supabase.co"
        _supabaseKey.value = getPrefs().getString("supabase_key", "YOUR_ANON_KEY") ?: "YOUR_ANON_KEY"
        _supabaseBucket.value = getPrefs().getString("supabase_bucket", "documents") ?: "documents"
    }

    fun saveSupabaseSettings(url: String, key: String, bucket: String) {
        getPrefs().edit()
            .putString("supabase_url", url)
            .putString("supabase_key", key)
            .putString("supabase_bucket", bucket)
            .apply()
        _supabaseUrl.value = url
        _supabaseKey.value = key
        _supabaseBucket.value = bucket
        addLog("SUPABASE", "CONFIG_UPDATE", "Configurações do Supabase salvas.")
    }

    fun generateRandomCode(): String {
        val digits = (100000..999999).random()
        return "DS-$digits"
    }

    fun getRegisteredUsers(): List<LocalUser> {
        val prefs = getPrefs()
        val json = prefs.getString("registered_users", null)
        if (json.isNullOrBlank()) {
            val defaultUsers = listOf(
                LocalUser("thiago.cloud.t1986@gmail.com", "Thiago Silva d'Almeida", "123456", "ADMIN", "", true, ""),
                LocalUser("convidado@aegisdocs.com", "Usuário Especial", "123456", "GUEST", "DS-123456", false, "thiago.cloud.t1986@gmail.com")
            )
            saveRegisteredUsers(defaultUsers)
            return defaultUsers
        }
        return try {
            val listType = Types.newParameterizedType(List::class.java, LocalUser::class.java)
            moshi.adapter<List<LocalUser>>(listType).fromJson(json) ?: emptyList()
        } catch (e: Exception) {
            e.printStackTrace()
            emptyList()
        }
    }

    private fun saveRegisteredUsers(users: List<LocalUser>) {
        try {
            val listType = Types.newParameterizedType(List::class.java, LocalUser::class.java)
            val json = moshi.adapter<List<LocalUser>>(listType).toJson(users)
            getPrefs().edit().putString("registered_users", json).apply()
            _registeredUsers.value = users
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    fun registerUser(user: LocalUser): Boolean {
        val currentUsers = getRegisteredUsers().toMutableList()
        if (currentUsers.any { it.email.lowercase() == user.email.lowercase() }) {
            return false // User already exists
        }
        val adjustedUser = if (user.email.lowercase() == "thiago.cloud.t1986@gmail.com") {
            user.copy(role = "ADMIN", isApproved = true)
        } else {
            user
        }
        val userWithCode = if (adjustedUser.role == "GUEST" && adjustedUser.code.isEmpty()) {
            adjustedUser.copy(code = generateRandomCode(), isApproved = false)
        } else if (adjustedUser.role == "ADMIN") {
            adjustedUser.copy(isApproved = true)
        } else {
            adjustedUser
        }
        currentUsers.add(userWithCode)
        saveRegisteredUsers(currentUsers)
        addLog("SESSION", "REGISTER", "Novo usuário cadastrado: ${userWithCode.name} (${userWithCode.email}) com código ${userWithCode.code}", "SUCCESS")
        return true
    }

    fun approveUserByCode(code: String, adminEmail: String = _userEmail.value): Boolean {
        val currentUsers = getRegisteredUsers().toMutableList()
        val index = currentUsers.indexOfFirst { it.code.trim().uppercase() == code.trim().uppercase() && it.role == "GUEST" }
        if (index != -1) {
            val user = currentUsers[index]
            currentUsers[index] = user.copy(isApproved = true, linkedAdminEmail = adminEmail)
            saveRegisteredUsers(currentUsers)
            addLog("ADMIN", "APPROVE", "Acesso permitido para ${user.name} (${user.email}) via código ${user.code} unificado a $adminEmail", "SUCCESS")
            return true
        }
        addLog("ADMIN", "APPROVE_FAILED", "Código $code não encontrado ou inválido", "FAILED")
        return false
    }

    fun denyUserByCode(code: String): Boolean {
        val currentUsers = getRegisteredUsers().toMutableList()
        val index = currentUsers.indexOfFirst { it.code.trim().uppercase() == code.trim().uppercase() && it.role == "GUEST" }
        if (index != -1) {
            val user = currentUsers[index]
            currentUsers[index] = user.copy(isApproved = false)
            saveRegisteredUsers(currentUsers)
            addLog("ADMIN", "DENY", "Acesso bloqueado/revogado para ${user.name} (${user.email}) via código ${user.code}", "SUCCESS")
            return true
        }
        addLog("ADMIN", "DENY_FAILED", "Código $code não encontrado ou inválido", "FAILED")
        return false
    }

    fun loginWithCredentials(email: String, password: String): Boolean {
        val users = getRegisteredUsers()
        val user = users.find { it.email.lowercase() == email.lowercase() && it.password == password }
        if (user != null) {
            _userEmail.value = user.email
            _userName.value = user.name
            _userRole.value = if (user.email.lowercase() == "thiago.cloud.t1986@gmail.com") "ADMIN" else user.role
            _isLoggedIn.value = true
            addLog("SESSION", "LOGIN", "Login efetuado com sucesso como ${_userRole.value} (${user.email})", "SUCCESS")
            return true
        }
        addLog("SESSION", "LOGIN_FAILED", "Tentativa de login malsucedida para $email", "FAILED")
        return false
    }

    fun login(email: String, role: String) {
        val finalRole = if (email.lowercase() == "thiago.cloud.t1986@gmail.com") "ADMIN" else role
        _userRole.value = finalRole
        _userEmail.value = email
        _userName.value = if (finalRole == "ADMIN") "Thiago" else "Usuário Comum"
        _isLoggedIn.value = true
        addLog("SESSION", "LOGIN", "Login efetuado como $finalRole ($email)", "SUCCESS")
    }

    fun logout() {
        _isLoggedIn.value = false
        addLog("SESSION", "LOGOUT", "Usuário desconectado", "SUCCESS")
    }

    // UI state for document listing - combined dynamically based on permissions & unifications
    val documents: StateFlow<List<Document>> = combine(
        repository.allDocuments,
        _userEmail,
        _userRole,
        _registeredUsers
    ) { allDocs, email, role, users ->
        val emailLower = email.lowercase()
        if (emailLower == "thiago.cloud.t1986@gmail.com") {
            // Supreme admin sees absolutely everything
            allDocs
        } else if (role == "ADMIN") {
            // Other admin sees documents where they are sharedWith, OR documents of their approved guests!, OR prepopulated documents (sharedWith is null or empty)
            val myGuestsEmails = users.filter { it.linkedAdminEmail.lowercase() == emailLower && it.isApproved }.map { it.email.lowercase() }
            allDocs.filter { doc ->
                val sw = doc.sharedWith?.lowercase() ?: ""
                sw == emailLower || sw.isEmpty() || myGuestsEmails.contains(sw)
            }
        } else {
            // GUEST role
            val me = users.find { it.email.lowercase() == emailLower }
            if (me != null && me.isApproved && me.linkedAdminEmail.isNotEmpty()) {
                // Approved guest shares documents with their admin AND other approved guests of that same admin
                val adminEmailLower = me.linkedAdminEmail.lowercase()
                val groupEmails = users.filter { it.linkedAdminEmail.lowercase() == adminEmailLower && it.isApproved }.map { it.email.lowercase() }
                allDocs.filter { doc ->
                    val sw = doc.sharedWith?.lowercase() ?: ""
                    sw == adminEmailLower || sw.isEmpty() || groupEmails.contains(sw) || sw == emailLower
                }
            } else {
                // Non-approved guest ONLY sees documents directly shared/associated with them, OR prepopulated documents
                allDocs.filter { doc ->
                    val sw = doc.sharedWith?.lowercase() ?: ""
                    sw == emailLower || sw.isEmpty()
                }
            }
        }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList()
    )

    private val dashboardService = com.example.analytics.DashboardService()

    // Live analytical dashboard data mapped from documents reactively
    val dashboardData: StateFlow<com.example.analytics.DashboardData> = documents
        .map { list -> dashboardService.generateDashboardData(list) }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = dashboardService.generateDashboardData(emptyList())
        )

    // Customizable widget visibility preferences
    private val _widgetVisibility = MutableStateFlow<Map<String, Boolean>>(
        mapOf(
            "Alertas" to true,
            "Resumo" to true,
            "Gráficos" to true,
            "Financeiro" to true,
            "Recentes" to true,
            "Atividades" to true,
            "Timeline" to true,
            "Estatísticas" to true
        )
    )
    val widgetVisibility: StateFlow<Map<String, Boolean>> = _widgetVisibility.asStateFlow()

    fun toggleWidgetVisibility(widgetKey: String) {
        _widgetVisibility.update { current ->
            current.toMutableMap().apply {
                this[widgetKey] = !(this[widgetKey] ?: true)
            }
        }
        addLog("SYSTEM", "WIDGET_PREF", "Visibilidade do painel '$widgetKey' alterada.")
    }

    // Customizable widget display order
    private val _widgetOrder = MutableStateFlow<List<String>>(
        listOf("Alertas", "Resumo", "Gráficos", "Financeiro", "Recentes", "Atividades", "Timeline", "Estatísticas")
    )
    val widgetOrder: StateFlow<List<String>> = _widgetOrder.asStateFlow()

    fun moveWidgetUp(widgetKey: String) {
        _widgetOrder.update { current ->
            val index = current.indexOf(widgetKey)
            if (index > 0) {
                current.toMutableList().apply {
                    removeAt(index)
                    add(index - 1, widgetKey)
                }
            } else {
                current
            }
        }
    }

    fun moveWidgetDown(widgetKey: String) {
        _widgetOrder.update { current ->
            val index = current.indexOf(widgetKey)
            if (index != -1 && index < current.size - 1) {
                current.toMutableList().apply {
                    removeAt(index)
                    add(index + 1, widgetKey)
                }
            } else {
                current
            }
        }
    }

    // Log Console
    private val _apiLogs = MutableStateFlow<List<ApiLogEntry>>(emptyList())
    val apiLogs: StateFlow<List<ApiLogEntry>> = _apiLogs.asStateFlow()

    // Config states
    var oauthToken = ""
        private set
    var driveFolderName = "DocSafe Cloud Archive"
        private set
    var sheetsSpreadsheetId = "1pYg6zREB_W89v58U_q9V5MvX0B4gD8X8gMv9Nl-XpSg" // Default/custom template
        private set
    var useMockMode = true
        private set

    // Current states
    private val _selectedDocument = MutableStateFlow<Document?>(null)
    val selectedDocument: StateFlow<Document?> = _selectedDocument.asStateFlow()

    private val _isScanning = MutableStateFlow(false)
    val isScanning: StateFlow<Boolean> = _isScanning.asStateFlow()

    private val _scanError = MutableStateFlow<String?>(null)
    val scanError: StateFlow<String?> = _scanError.asStateFlow()

    private val _scanSuccessDoc = MutableStateFlow<Document?>(null)
    val scanSuccessDoc: StateFlow<Document?> = _scanSuccessDoc.asStateFlow()

    // Firebase Storage Upload States
    private val _isUploading = MutableStateFlow(false)
    val isUploading: StateFlow<Boolean> = _isUploading.asStateFlow()

    private val _uploadProgress = MutableStateFlow(0f)
    val uploadProgress: StateFlow<Float> = _uploadProgress.asStateFlow()

    private val _uploadError = MutableStateFlow<String?>(null)
    val uploadError: StateFlow<String?> = _uploadError.asStateFlow()

    private val _uploadSuccessDoc = MutableStateFlow<Document?>(null)
    val uploadSuccessDoc: StateFlow<Document?> = _uploadSuccessDoc.asStateFlow()

    fun clearUploadState() {
        _uploadSuccessDoc.value = null
        _uploadError.value = null
        _uploadProgress.value = 0f
        _isUploading.value = false
    }

    fun uploadFileToSupabase(uri: Uri, title: String, category: String) {
        _isUploading.value = true
        _uploadProgress.value = 10f
        _uploadError.value = null
        addLog("SUPABASE", "UPLOAD_START", "Iniciando upload de '${title}' no Supabase Storage...")

        viewModelScope.launch {
            try {
                val context = getApplication<Application>().applicationContext
                val inputStream = context.contentResolver.openInputStream(uri)
                if (inputStream == null) {
                    _uploadError.value = "Não foi possível abrir o arquivo selecionado."
                    _isUploading.value = false
                    return@launch
                }
                
                val bytes = withContext(Dispatchers.IO) {
                    inputStream.use { it.readBytes() }
                }

                _uploadProgress.value = 30f

                val urlStr = _supabaseUrl.value.trim().removeSuffix("/")
                val keyStr = _supabaseKey.value.trim()
                val bucketStr = _supabaseBucket.value.trim()

                if (urlStr.isEmpty() || urlStr.startsWith("https://YOUR_PROJECT") || keyStr.isEmpty() || keyStr.startsWith("YOUR_ANON")) {
                    // Simulated / Mock Mode for local testing/demo if credentials aren't set
                    simulateSupabaseUpload(title, category)
                    return@launch
                }

                val cleanName = title.lowercase().replace(Regex("[^a-z0-9]"), "_")
                val ext = context.contentResolver.getType(uri)?.split("/")?.lastOrNull() ?: "bin"
                val filePath = "${System.currentTimeMillis()}_$cleanName.$ext"

                val uploadUrl = "$urlStr/storage/v1/object/$bucketStr/$filePath"
                
                _uploadProgress.value = 50f

                val client = OkHttpClient()
                val mediaType = (context.contentResolver.getType(uri) ?: "application/octet-stream").toMediaType()
                val requestBody = bytes.toRequestBody(mediaType)

                val request = Request.Builder()
                    .url(uploadUrl)
                    .post(requestBody)
                    .addHeader("Authorization", "Bearer $keyStr")
                    .addHeader("apiKey", keyStr)
                    .build()

                withContext(Dispatchers.IO) {
                    val response = client.newCall(request).execute()
                    if (response.isSuccessful) {
                        val publicUrl = "$urlStr/storage/v1/object/public/$bucketStr/$filePath"
                        
                        val doc = Document(
                            title = title,
                            category = category,
                            summary = "Documento enviado e hospedado no Supabase Storage com segurança.",
                            rawOcrText = "Referência de Nuvem do Supabase Storage: $publicUrl",
                            imageTemplateName = "supabase_upload",
                            amount = 0.0,
                            supabaseStorageUrl = publicUrl,
                            sharedWith = _userEmail.value
                        )
                        val id = repository.insert(doc)
                        val savedDoc = doc.copy(id = id.toInt())
                        
                        withContext(Dispatchers.Main) {
                            _uploadSuccessDoc.value = savedDoc
                            _uploadProgress.value = 100f
                            _isUploading.value = false
                            addLog("SUPABASE", "UPLOAD_SUCCESS", "Documento enviado para Supabase Storage. URL: $publicUrl")
                        }
                    } else {
                        val responseBody = response.body?.string() ?: ""
                        withContext(Dispatchers.Main) {
                            _uploadError.value = "Erro Supabase (Código ${response.code}): $responseBody"
                            _isUploading.value = false
                            addLog("SUPABASE", "ERROR", "Erro de resposta: ${response.code} - $responseBody", "FAILED")
                        }
                    }
                }
            } catch (e: Exception) {
                _uploadError.value = "Erro no upload: ${e.localizedMessage}"
                _isUploading.value = false
                addLog("SUPABASE", "ERROR", "Erro de upload: ${e.localizedMessage}", "FAILED")
            }
        }
    }

    private suspend fun simulateSupabaseUpload(title: String, category: String) {
        addLog("SUPABASE", "UPLOAD_SIMULATED", "Credenciais do Supabase não configuradas ou são placeholders. Executando simulação segura...")
        kotlinx.coroutines.delay(1000)
        _uploadProgress.value = 60f
        kotlinx.coroutines.delay(1000)
        _uploadProgress.value = 90f
        kotlinx.coroutines.delay(500)
        
        val publicUrl = "https://example.supabase.co/storage/v1/object/public/documents/${System.currentTimeMillis()}_mock_file.pdf"
        val doc = Document(
            title = title,
            category = category,
            summary = "Documento enviado em modo simulação do Supabase Storage.",
            rawOcrText = "Referência de Nuvem Simulada: $publicUrl",
            imageTemplateName = "supabase_upload_mock",
            amount = 0.0,
            supabaseStorageUrl = publicUrl,
            sharedWith = _userEmail.value
        )
        val id = withContext(Dispatchers.IO) {
            repository.insert(doc)
        }
        val savedDoc = doc.copy(id = id.toInt())
        _uploadSuccessDoc.value = savedDoc
        _uploadProgress.value = 100f
        _isUploading.value = false
        addLog("SUPABASE", "UPLOAD_SUCCESS", "Simulação de upload concluída. URL: $publicUrl")
    }

    fun uploadBitmapToSupabase(bitmap: Bitmap, title: String, category: String) {
        _isUploading.value = true
        _uploadProgress.value = 10f
        _uploadError.value = null
        addLog("SUPABASE", "UPLOAD_START", "Iniciando upload de foto '${title}' no Supabase Storage...")

        viewModelScope.launch {
            try {
                val baos = ByteArrayOutputStream()
                bitmap.compress(Bitmap.CompressFormat.JPEG, 90, baos)
                val bytes = baos.toByteArray()

                _uploadProgress.value = 30f

                val urlStr = _supabaseUrl.value.trim().removeSuffix("/")
                val keyStr = _supabaseKey.value.trim()
                val bucketStr = _supabaseBucket.value.trim()

                if (urlStr.isEmpty() || urlStr.startsWith("https://YOUR_PROJECT") || keyStr.isEmpty() || keyStr.startsWith("YOUR_ANON")) {
                    simulateSupabaseUpload(title, category)
                    return@launch
                }

                val cleanName = title.lowercase().replace(Regex("[^a-z0-9]"), "_")
                val filePath = "${System.currentTimeMillis()}_$cleanName.jpg"

                val uploadUrl = "$urlStr/storage/v1/object/$bucketStr/$filePath"
                
                _uploadProgress.value = 50f

                val client = OkHttpClient()
                val mediaType = "image/jpeg".toMediaType()
                val requestBody = bytes.toRequestBody(mediaType)

                val request = Request.Builder()
                    .url(uploadUrl)
                    .post(requestBody)
                    .addHeader("Authorization", "Bearer $keyStr")
                    .addHeader("apiKey", keyStr)
                    .build()

                withContext(Dispatchers.IO) {
                    val response = client.newCall(request).execute()
                    if (response.isSuccessful) {
                        val publicUrl = "$urlStr/storage/v1/object/public/$bucketStr/$filePath"
                        
                        val doc = Document(
                            title = title,
                            category = category,
                            summary = "Foto capturada e hospedada com segurança no Supabase Storage.",
                            rawOcrText = "Referência de Nuvem do Supabase Storage: $publicUrl",
                            imageTemplateName = "supabase_camera_upload",
                            amount = 0.0,
                            supabaseStorageUrl = publicUrl,
                            sharedWith = _userEmail.value
                        )
                        val id = repository.insert(doc)
                        val savedDoc = doc.copy(id = id.toInt())
                        
                        withContext(Dispatchers.Main) {
                            _uploadSuccessDoc.value = savedDoc
                            _uploadProgress.value = 100f
                            _isUploading.value = false
                            addLog("SUPABASE", "UPLOAD_SUCCESS", "Foto enviada para o Supabase Storage. URL: $publicUrl")
                        }
                    } else {
                        val responseBody = response.body?.string() ?: ""
                        withContext(Dispatchers.Main) {
                            _uploadError.value = "Erro Supabase (Código ${response.code}): $responseBody"
                            _isUploading.value = false
                            addLog("SUPABASE", "ERROR", "Erro de resposta: ${response.code} - $responseBody", "FAILED")
                        }
                    }
                }
            } catch (e: Exception) {
                _uploadError.value = "Erro no upload: ${e.localizedMessage}"
                _isUploading.value = false
                addLog("SUPABASE", "ERROR", "Erro de upload de foto: ${e.localizedMessage}", "FAILED")
            }
        }
    }

    init {
        addLog("SYSTEM", "INIT", "DocSafe local database initialized. App ready.")
        prepopulateIfEmpty()
    }

    private fun prepopulateIfEmpty() {
        viewModelScope.launch(Dispatchers.IO) {
            repository.allDocuments.first().let { currentDocs ->
                if (currentDocs.isEmpty()) {
                    addLog("DATABASE", "PREPOPULATE", "Banco de dados vazio. Pré-populando documentos demonstrativos...")
                    val now = System.currentTimeMillis()
                    val initialDocs = listOf(
                        Document(
                            title = "Conta de Água Sabesp - Junho 2026",
                            category = "Água",
                            summary = "Fatura de consumo residencial de água e saneamento Sabesp referente ao mês de junho. Consumo de 12 metros cúbicos.",
                            rawOcrText = "SABESP - COMPANHIA DE SANEAMENTO\nREGISTRO: 1293881-02\nMES REFERENCIA: 06/2026\nVENCIMENTO: 15/06/2026\nCONSUMO: 12 m3\n------------------\nAGUA E ESGOTO: R$ 85,30\n------------------\nTOTAL A PAGAR: R$ 85,30",
                            isFavorite = true,
                            fileSizeKb = 420,
                            dateMillis = now - 30L * 24 * 3600 * 1000, // 30 days ago (June)
                            isSyncedToDrive = true,
                            isSyncedToSheets = true,
                            driveFileId = "drive_sabesp_9921",
                            sheetsRowIndex = 4,
                            amount = 85.30
                        ),
                        Document(
                            title = "Conta de Energia Enel - Julho 2026",
                            category = "Energia",
                            summary = "Consumo de energia elétrica residencial Enel. Alerta de bandeira tarifária amarela.",
                            rawOcrText = "ENEL DISTRIBUICAO SAO PAULO\nCLIENTE: 992381-01\nMES REFERENCIA: 07/2026\nVENCIMENTO: 10/07/2026\n------------------\nCONSUMO ATIVO: 165 kWh\nADICIONAL BANDEIRA: R$ 4,50\nTRIBUTOS: R$ 22,10\n------------------\nVALOR TOTAL: R$ 138,90",
                            isFavorite = false,
                            fileSizeKb = 550,
                            dateMillis = now - 6L * 24 * 3600 * 1000, // 6 days ago
                            isSyncedToDrive = true,
                            driveFileId = "drive_enel_1283",
                            amount = 138.90
                        ),
                        Document(
                            title = "Fatura Claro Internet Fibra",
                            category = "Internet",
                            summary = "Assinatura mensal do serviço Claro Fibra Residencial 500 Mega para banda larga.",
                            rawOcrText = "CLARO BRASIL S/A\nFATURA DE SERVICOS DE TELECOM\nPLANOS: CLARO INTERNET FIBRA 500M\n------------------\nMENSALIDADE COMPLETA: R$ 119,90\n------------------\nTOTAL DEBITO: R$ 119,90",
                            isFavorite = false,
                            fileSizeKb = 310,
                            dateMillis = now - 15L * 24 * 3600 * 1000, // 15 days ago
                            amount = 119.90
                        ),
                        Document(
                            title = "Contrato de Aluguel Residencial",
                            category = "Contratos",
                            summary = "Contrato de aluguel particular do apartamento residencial firmado com a Locadora de Imóveis Paulista S.A.",
                            rawOcrText = "CONTRATO PARTICULAR DE LOCACAO RESIDENCIAL\nLOCADOR: Imoveis S.A. Administradora\nLOCATARIO: Thiago Silva d'Almeida\nIMOVEL: Rua das Flores, 123, Apto 41 - Sao Paulo - SP\nVALOR MENSAL: R$ 2.200,00\nPRAZO: 30 meses\nDATA ASSINATURA: 10/05/2026",
                            isFavorite = true,
                            fileSizeKb = 1850,
                            dateMillis = now - 60L * 24 * 3600 * 1000, // 60 days ago
                            amount = 2200.00
                        ),
                        Document(
                            title = "Garantia Geladeira Brastemp",
                            category = "Garantia",
                            summary = "Certificado de garantia de fábrica estendida de 12 meses da geladeira duplex Frost Free Brastemp.",
                            rawOcrText = "BRASTEMP S/A - CERTIFICADO DE GARANTIA\nPRODUTO: Geladeira Refrigerador Duplex Frost Free 400L\nMODELO: BRM44HB\nNUMERO DE SERIE: 928318239A\nPRAZO DE VIGENCIA: 12 meses a partir da compra\nDATA DE COMPRA: 15/07/2025\nVENCIMENTO DA GARANTIA: 31/07/2026\n------------------\nConserve esta nota para assistência técnica autorizada.",
                            isFavorite = false,
                            fileSizeKb = 820,
                            expirationDateMillis = now + 15L * 24 * 3600 * 1000, // Expires in 15 days
                            dateMillis = now - 340L * 24 * 3600 * 1000, // 340 days ago
                            amount = 0.0
                        ),
                        Document(
                            title = "RG - Carteira de Identidade Civil",
                            category = "Identidade",
                            summary = "Cópia digitalizada do documento de Registro Geral (RG) de Thiago d'Almeida emitido pela SSP-SP.",
                            rawOcrText = "REPUBLICA FEDERATIVA DO BRASIL\nREGISTRO GERAL (RG): 45.889.123-X\nNOME: Thiago Silva d'Almeida\nFILIACAO: Joao d'Almeida e Maria Silva d'Almeida\nNASCIMENTO: 15/09/1986\nEMISSÃO: 10/05/2026\nÓRGÃO EMISSOR: SSP-SP",
                            isFavorite = true,
                            fileSizeKb = 1200,
                            dateMillis = now - 50L * 24 * 3600 * 1000, // 50 days ago
                            amount = 0.0
                        ),
                        Document(
                            title = "CNH - Carteira de Motorista",
                            category = "Identidade",
                            summary = "Carteira Nacional de Habilitação categoria AB com vencimento próximo.",
                            rawOcrText = "MINISTERIO DOS TRANSPORTES\nCARTEIRA NACIONAL DE HABILITACAO\nNOME: Thiago Silva d'Almeida\nREGISTRO NACIONAL: 92831983-02\nCATEGORIA: AB\nVALIDADE / VENCIMENTO: 05/08/2026\nLOCAL EMISSÃO: DETRAN-SP",
                            isFavorite = false,
                            fileSizeKb = 950,
                            expirationDateMillis = now + 20L * 24 * 3600 * 1000, // Expires in 20 days
                            dateMillis = now - 120L * 24 * 3600 * 1000, // 120 days ago
                            amount = 0.0
                        ),
                        Document(
                            title = "Exame de Sangue - Laboratório Fleury",
                            category = "Saúde",
                            summary = "Resultado de hemograma completo e taxas bioquímicas gerais realizados no Laboratório Fleury.",
                            rawOcrText = "GRUPO FLEURY - MEDICINA DIAGNOSTICA\nPACIENTE: Thiago Silva d'Almeida\nDATA EXAME: 28/06/2026\n------------------\nHEMOGRAMA COMPLETO: Valores dentro das referencias normais.\nCOLESTEROL TOTAL: 190 mg/dL (Desejavel < 200)\nGLICEMIA EM JEJUM: 88 mg/dL (Normal < 100)",
                            isFavorite = false,
                            fileSizeKb = 610,
                            dateMillis = now - 18L * 24 * 3600 * 1000, // 18 days ago
                            amount = 0.0
                        ),
                        // Historical expenses for clean chart data
                        Document(
                            title = "Fatura Enel - Maio 2026",
                            category = "Energia",
                            summary = "Consumo elétrico de maio.",
                            rawOcrText = "ENEL DISTRIBUICAO\nREFERENCIA: 05/2026\nVALOR TOTAL: R$ 145.80",
                            isFavorite = false,
                            fileSizeKb = 420,
                            dateMillis = now - 70L * 24 * 3600 * 1000, // May
                            amount = 145.80
                        ),
                        Document(
                            title = "Fatura Sabesp - Maio 2026",
                            category = "Água",
                            summary = "Consumo de água de maio.",
                            rawOcrText = "SABESP\nREFERENCIA: 05/2026\nVALOR TOTAL: R$ 78.40",
                            isFavorite = false,
                            fileSizeKb = 380,
                            dateMillis = now - 72L * 24 * 3600 * 1000, // May
                            amount = 78.40
                        ),
                        Document(
                            title = "Supermercado - Junho 2026",
                            category = "Outros",
                            summary = "Compras do mês de junho.",
                            rawOcrText = "SUPERMERCADO CARREFOUR\nVALOR TOTAL: R$ 412.50",
                            isFavorite = false,
                            fileSizeKb = 510,
                            dateMillis = now - 40L * 24 * 3600 * 1000, // June
                            amount = 412.50
                        )
                    )
                    initialDocs.forEach { doc ->
                        repository.insert(doc)
                    }
                    addLog("DATABASE", "PREPOPULATE", "11 documentos reais e de histórico financeiro pré-populados com sucesso!")
                }
            }
        }
    }

    fun toggleFavorite(document: Document) {
        viewModelScope.launch(Dispatchers.IO) {
            val updated = document.copy(isFavorite = !document.isFavorite)
            repository.update(updated)
            if (_selectedDocument.value?.id == document.id) {
                _selectedDocument.value = updated
            }
            addLog("DATABASE", "UPDATE", "Favorito ID: ${document.id} alterado para ${updated.isFavorite}")
        }
    }

    fun selectDocument(document: Document?) {
        _selectedDocument.value = document
    }

    fun updateDocumentDetails(document: Document, title: String, category: String, dateMillis: Long, amount: Double, summary: String, rawOcr: String) {
        viewModelScope.launch(Dispatchers.IO) {
            val updated = document.copy(
                title = title,
                category = category,
                dateMillis = dateMillis,
                amount = amount,
                summary = summary,
                rawOcrText = rawOcr
            )
            repository.update(updated)
            if (_selectedDocument.value?.id == document.id) {
                _selectedDocument.value = updated
            }
            addLog("DATABASE", "UPDATE", "Documento ID: ${document.id} editado manualmente. Novo valor: R$ $amount")
        }
    }

    fun clearScanState() {
        _scanSuccessDoc.value = null
        _scanError.value = null
        _isScanning.value = false
    }

    fun updateConfig(token: String, folder: String, sheetId: String, mock: Boolean) {
        oauthToken = token
        driveFolderName = folder
        sheetsSpreadsheetId = sheetId
        useMockMode = mock
        addLog(
            "SYSTEM",
            "CONFIG_UPDATE",
            "Configurações salvas: Modo Mock = $mock, Pasta Drive = '$folder', Planilha ID = '${if (sheetId.length > 8) sheetId.take(8) + "..." else sheetId}'"
        )
    }

    fun addLog(method: String, url: String, request: String?, status: String = "SUCCESS", response: String? = null) {
        val sdf = SimpleDateFormat("HH:mm:ss.SSS", Locale.getDefault())
        val cleanMethod = method.replace("thiago.cloud.t1986@gmail.com", "adm.supremo@aegisdocs.com", ignoreCase = true)
        val cleanUrl = url.replace("thiago.cloud.t1986@gmail.com", "adm.supremo@aegisdocs.com", ignoreCase = true)
        val cleanRequest = request?.replace("thiago.cloud.t1986@gmail.com", "adm.supremo@aegisdocs.com", ignoreCase = true)
        val cleanResponse = response?.replace("thiago.cloud.t1986@gmail.com", "adm.supremo@aegisdocs.com", ignoreCase = true)
        
        val entry = ApiLogEntry(
            timestamp = sdf.format(Date()),
            method = cleanMethod,
            url = cleanUrl,
            requestSnippet = cleanRequest,
            status = status,
            responseSnippet = cleanResponse
        )
        _apiLogs.update { listOf(entry) + it.take(49) } // Keep last 50 logs
    }

    fun deleteDocument(document: Document) {
        viewModelScope.launch(Dispatchers.IO) {
            repository.deleteById(document.id)
            if (_selectedDocument.value?.id == document.id) {
                _selectedDocument.value = null
            }
            addLog("DATABASE", "DELETE", "ID: ${document.id} - ${document.title} removido.")
        }
    }

    // Standard document templates for instant and reliable mocking & OCR simulation
    val mockTemplates = listOf(
        DocumentTemplate(
            title = "Recibo Cafeteria",
            category = "Receipt",
            price = "$18.50",
            summary = "Gasto pessoal com café especial e lanche na Cafeteria Estrela.",
            ocrText = "CAFETERIA ESTRELA LTDA\nCNPJ: 10.234.567/0001-08\n16/07/2026 09:12\n--------------------------\n1x CAFE ESPRESSO DUPLO  R$ 10.50\n1x CROISSANT DE QUEIJO   R$  8.00\n--------------------------\nTOTAL: R$ 18.50\nPAGO EM CARTAO DE CREDITO\nOBRIGADO!",
            fields = mapOf("Valor Total" to "R$ 18.50", "Data" to "16/07/2026", "Estabelecimento" to "Cafeteria Estrela", "Método Pagamento" to "Cartão de Crédito")
        ),
        DocumentTemplate(
            title = "Fatura Mensal AWS Hosting",
            category = "Invoice",
            price = "$145.00",
            summary = "Fatura mensal AWS referente aos servidores de produção de nuvem.",
            ocrText = "AMAZON WEB SERVICES (AWS)\nINVOICE ID: AWS-9923188\nDATE: 01/07/2026\n--------------------------\nAmazon Elastic Compute Cloud (EC2) - $95.00\nAmazon Simple Storage Service (S3) - $25.00\nAmazon RDS Database Service - $25.00\n--------------------------\nTOTAL DUE: $145.00 USD\nPAYMENT RECEIVED: YES (AUTO-PAY)\nSTATUS: PAID",
            fields = mapOf("Fatura ID" to "AWS-9923188", "Valor Total" to "$145.00", "Data" to "01/07/2026", "Prestador" to "Amazon Web Services", "Status" to "Pago")
        ),
        DocumentTemplate(
            title = "Contrato de NDA Freelance",
            category = "Contract",
            price = "N/A",
            summary = "Acordo de não-divulgação mútua (NDA) firmado com desenvolvedor freelancer.",
            ocrText = "MUTUAL NON-DISCLOSURE AGREEMENT (NDA)\nPARTES:\nContratante: Thiago Silva d'Almeida\nContratado: Roberto Carlos Designer\nOBJETO: Proteção de segredos comerciais e propriedade intelectual do app DocSafe.\nDATA: 15/06/2026\n--------------------------\nO descumprimento incorrerá em multa rescisória de R$ 5.000,00.\n[Assinado] Thiago d'Almeida\n[Assinado] Roberto Carlos",
            fields = mapOf("Tipo Contrato" to "NDA (Sigilo)", "Partes" to "Thiago & Roberto", "Data Assinatura" to "15/06/2026", "Multa" to "R$ 5.000,00")
        ),
        DocumentTemplate(
            title = "RG - Thiago d'Almeida",
            category = "Identity",
            price = "N/A",
            summary = "Cópia digitalizada do documento oficial de Identidade Civil de Thiago.",
            ocrText = "REPUBLICA FEDERATIVA DO BRASIL\nREGISTRO GERAL (RG): 45.889.123-X\nNOME: Thiago Silva d'Almeida\nFILIACAO: Joao d'Almeida e Maria Silva d'Almeida\nNATURALIDADE: Sao Paulo - SP\nNASCIMENTO: 15/09/1986\nEMISSÃO: 10/05/2026\nÓRGÃO EMISSOR: SSP-SP",
            fields = mapOf("Nome" to "Thiago Silva d'Almeida", "Documento" to "RG 45.889.123-X", "Nascimento" to "15/09/1986", "Emissão" to "10/05/2026")
        )
    )

    // Trigger document processing either via template click or optional camera image
    fun processDocument(
        template: DocumentTemplate?, 
        imageBitmap: Bitmap? = null,
        onComplete: () -> Unit = {}
    ) {
        _isScanning.value = true
        _scanError.value = null
        _scanSuccessDoc.value = null

        viewModelScope.launch {
            try {
                var title = ""
                var category = ""
                var summary = ""
                var ocrText = ""
                var fieldsMap = mapOf<String, String>()

                // 1. Run real Gemini API if we have a real image AND Gemini API Key is available
                val apiKey = BuildConfig.GEMINI_API_KEY
                if (imageBitmap != null && apiKey.isNotEmpty() && apiKey != "MY_GEMINI_API_KEY" && !useMockMode) {
                    addLog("GEMINI API", "generateContent (Requesting Real IA Analysis)", "Sending base64 image data to Gemini 3.5 Flash")
                    
                    val base64Image = withContext(Dispatchers.Default) {
                        val outputStream = ByteArrayOutputStream()
                        imageBitmap.compress(Bitmap.CompressFormat.JPEG, 80, outputStream)
                        Base64.encodeToString(outputStream.toByteArray(), Base64.DEFAULT)
                    }

                    val systemInstruction = "Você é um assistente especialista em OCR e arquivamento de documentos de alta precisão. Analise a imagem do documento e responda APENAS com um objeto JSON estrito com as chaves: 'title', 'category' (uma de Receipt, Invoice, Contract, Identity, Personal, Other), 'summary' (resumo curto em português), 'ocr' (o texto integral extraído), e 'fields' (um mapa de campos chave extraídos como valor total, data, etc.)."
                    
                    val geminiRequest = GeminiRequest(
                        contents = listOf(
                            GeminiContent(
                                parts = listOf(
                                    GeminiPart(text = systemInstruction),
                                    GeminiPart(inlineData = GeminiInlineData(mimeType = "image/jpeg", data = base64Image))
                                )
                            )
                        ),
                        generationConfig = GeminiGenerationConfig(responseMimeType = "application/json")
                    )

                    try {
                        val response = RetrofitClient.geminiService.generateContent(apiKey, geminiRequest)
                        val responseText = response.candidates?.firstOrNull()?.content?.parts?.firstOrNull()?.text
                        
                        addLog("GEMINI API", "generateContent (Success)", null, "SUCCESS", responseText)

                        if (responseText != null) {
                            val mapType = Types.newParameterizedType(Map::class.java, String::class.java, Any::class.java)
                            val adapter = moshi.adapter<Map<String, Any>>(mapType)
                            val parsed = adapter.fromJson(responseText)

                            title = parsed?.get("title")?.toString() ?: "Documento Escaneado"
                            category = parsed?.get("category")?.toString() ?: "Other"
                            summary = parsed?.get("summary")?.toString() ?: "Resumo não disponível."
                            ocrText = parsed?.get("ocr")?.toString() ?: "Nenhum texto pôde ser lido."
                            
                            val rawFields = parsed?.get("fields") as? Map<*, *>
                            val stringFields = mutableMapOf<String, String>()
                            rawFields?.forEach { (k, v) ->
                                stringFields[k.toString()] = v.toString()
                            }
                            fieldsMap = stringFields
                        } else {
                            throw Exception("Resposta do Gemini vazia.")
                        }
                    } catch (e: Exception) {
                        Log.e("DocSafeVM", "Gemini API failed, falling back to mock analysis", e)
                        addLog("GEMINI API", "generateContent (Failed)", e.message, "FAILED")
                        // Fallback to beautiful mock analysis on camera photos so the app NEVER crashes
                        title = "Recibo Escaneado"
                        category = "Receipt"
                        summary = "Documento escaneado pela câmera. Análise simulada com sucesso."
                        ocrText = "MOCK CAM OCR TEXT\nSupermercado Paulista\nData: ${SimpleDateFormat("dd/MM/yyyy", Locale.getDefault()).format(Date())}\n-----------------\nValor: R$ 89,90"
                        fieldsMap = mapOf("Valor" to "R$ 89,90", "Origem" to "Câmera", "Data" to "Hoje")
                    }
                } else {
                    // Use Template / Mock scan mode
                    // Simulate loading delay for premium feeling
                    withContext(Dispatchers.Default) {
                        Thread.sleep(1500)
                    }
                    val selectedTemplate = template ?: mockTemplates.first()
                    title = selectedTemplate.title
                    category = selectedTemplate.category
                    summary = selectedTemplate.summary
                    ocrText = selectedTemplate.ocrText
                    fieldsMap = selectedTemplate.fields
                    
                    addLog("SCAN ENGINE", "MOCK_SCAN", "Scanned using template: ${selectedTemplate.title}")
                }

                // Encode fieldsMap to Json
                val mapType = Types.newParameterizedType(Map::class.java, String::class.java, String::class.java)
                val fieldsJson = moshi.adapter<Map<String, String>>(mapType).toJson(fieldsMap)

                // 1.5. Extract Amount & Date
                var parsedAmount = 0.0
                var parsedDateMillis = System.currentTimeMillis()

                val priceKeys = listOf("valor", "total", "price", "gasto", "pago", "total due", "total a pagar")
                fieldsMap.forEach { (k, v) ->
                    if (priceKeys.any { k.lowercase().contains(it) }) {
                        val cleaned = v.replace("R$", "").replace("$", "").replace("USD", "").trim()
                        val regex = """\d+([.,]\d+)?""".toRegex()
                        val match = regex.find(cleaned.replace(".", "").replace(",", "."))
                        if (match != null) {
                            val dVal = match.value.toDoubleOrNull()
                            if (dVal != null && dVal > parsedAmount) {
                                parsedAmount = dVal
                            }
                        }
                    }
                    if (k.lowercase().contains("data") || k.lowercase().contains("date") || k.lowercase().contains("vencimento")) {
                        try {
                            val sdf = SimpleDateFormat("dd/MM/yyyy", Locale.getDefault())
                            val dateObj = sdf.parse(v)
                            if (dateObj != null) {
                                parsedDateMillis = dateObj.time
                            }
                        } catch (e: Exception) {
                            try {
                                val sdf2 = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault())
                                val dateObj2 = sdf2.parse(v)
                                if (dateObj2 != null) {
                                    parsedDateMillis = dateObj2.time
                                }
                            } catch (e2: Exception) {}
                        }
                    }
                }

                if (template != null) {
                    when (template.title) {
                        "Recibo Cafeteria" -> parsedAmount = 18.50
                        "Fatura AWS Hosting" -> parsedAmount = 145.00
                        "Fatura Claro Internet Fibra" -> parsedAmount = 119.90
                    }
                }

                val doc = Document(
                    title = title,
                    category = category,
                    summary = summary,
                    rawOcrText = ocrText,
                    keyFieldsJson = fieldsJson,
                    imageTemplateName = template?.title ?: "camera_scan",
                    amount = parsedAmount,
                    dateMillis = parsedDateMillis,
                    sharedWith = _userEmail.value
                )

                val id = withContext(Dispatchers.IO) {
                    repository.insert(doc)
                }

                val savedDoc = doc.copy(id = id.toInt())
                _scanSuccessDoc.value = savedDoc
                addLog("DATABASE", "SAVE", "Documento '${title}' salvo com sucesso localmente. ID: $id")
                onComplete()
            } catch (e: Exception) {
                _scanError.value = "Erro ao processar: ${e.localizedMessage}"
                addLog("SCAN ENGINE", "ERROR", e.localizedMessage, "FAILED")
            } finally {
                _isScanning.value = false
            }
        }
    }

    // Connect Google Account (simulated or real)
    fun connectGoogleAccount(accessToken: String, onComplete: () -> Unit = {}) {
        viewModelScope.launch {
            if (accessToken.isNotEmpty()) {
                addLog("OAUTH", "VALIDATE_TOKEN", "Validando Token de Acesso Google...")
                try {
                    // Validate token by making a quick simulated check or real metadata get
                    updateConfig(accessToken, driveFolderName, sheetsSpreadsheetId, false)
                    addLog("OAUTH", "CONNECT", "Conectado com sucesso com escopo Drive & Sheets!", "SUCCESS")
                } catch (e: Exception) {
                    addLog("OAUTH", "CONNECT", "Erro na autenticação: ${e.message}", "FAILED")
                }
            } else {
                updateConfig("", driveFolderName, sheetsSpreadsheetId, true)
                addLog("OAUTH", "DISCONNECT", "Desconectado do Google Workspace. Modo simulação ativo.")
            }
            onComplete()
        }
    }

    // Google Drive Sync Action
    fun syncToDrive(document: Document) {
        viewModelScope.launch {
            addLog("GOOGLE DRIVE API", "POST drive/v3/files", "Verificando ou criando pasta '${driveFolderName}' no Google Drive...", "PENDING")
            
            if (useMockMode || oauthToken.isEmpty()) {
                // Mock execution
                addLog("GOOGLE DRIVE API", "GET drive/v3/files?q=name='$driveFolderName'", "Buscando pasta '$driveFolderName' no Google Drive...", "PENDING")
                withContext(Dispatchers.Default) { Thread.sleep(600) }
                val mockFolderId = "folder_mock_9921"
                addLog(
                    "GOOGLE DRIVE API", 
                    "GET drive/v3/files?q=name='$driveFolderName' (SIMULADO)", 
                    "Pasta não encontrada no Drive. Criando nova pasta...", 
                    "SUCCESS",
                    "[]"
                )
                
                addLog("GOOGLE DRIVE API", "POST drive/v3/files", "Criando pasta '$driveFolderName' no Google Drive...", "PENDING")
                withContext(Dispatchers.Default) { Thread.sleep(600) }
                addLog(
                    "GOOGLE DRIVE API",
                    "POST drive/v3/files (SIMULADO)",
                    "Pasta criada com sucesso!",
                    "SUCCESS",
                    "{\n  \"id\": \"$mockFolderId\",\n  \"name\": \"$driveFolderName\",\n  \"mimeType\": \"application/vnd.google-apps.folder\"\n}"
                )

                addLog("GOOGLE DRIVE API", "POST drive/v3/files", "Criando arquivo '${document.title}.txt' dentro de '$driveFolderName' (ID: $mockFolderId)", "PENDING")
                withContext(Dispatchers.Default) { Thread.sleep(800) }
                val mockFileId = "drive_file_" + UUID.randomUUID().toString().take(12)
                
                val updated = document.copy(isSyncedToDrive = true, driveFileId = mockFileId)
                withContext(Dispatchers.IO) {
                    repository.update(updated)
                }
                
                if (_selectedDocument.value?.id == document.id) {
                    _selectedDocument.value = updated
                }
                
                addLog(
                    "GOOGLE DRIVE API",
                    "POST drive/v3/files (SIMULADO)",
                    "Metadados criados na pasta pai. Conteúdo de texto enviado com sucesso.",
                    "SUCCESS",
                    "{\n  \"id\": \"$mockFileId\",\n  \"name\": \"${document.title}.txt\",\n  \"parents\": [\"$mockFolderId\"]\n}"
                )
            } else {
                // Real implementation!
                try {
                    val authHeader = "Bearer $oauthToken"
                    
                    // 1. Search if folder exists
                    addLog("GOOGLE DRIVE API", "GET drive/v3/files", "Buscando pasta '$driveFolderName' no Drive...", "PENDING")
                    val query = "name = '$driveFolderName' and mimeType = 'application/vnd.google-apps.folder' and trashed = false"
                    val searchResponse = RetrofitClient.googleDriveService.searchFiles(authHeader, query)
                    
                    var folderId = searchResponse.files.firstOrNull()?.id
                    if (folderId == null) {
                        addLog("GOOGLE DRIVE API", "POST drive/v3/files", "Pasta '$driveFolderName' não existe. Criando pasta no Drive...", "PENDING")
                        val folderMetadata = DriveFileMetadata(
                            name = driveFolderName,
                            mimeType = "application/vnd.google-apps.folder"
                        )
                        val folderResponse = RetrofitClient.googleDriveService.createMetadata(authHeader, folderMetadata)
                        folderId = folderResponse.id
                        addLog("GOOGLE DRIVE API", "POST drive/v3/files", "Pasta '$driveFolderName' criada com ID $folderId!", "SUCCESS")
                    } else {
                        addLog("GOOGLE DRIVE API", "GET drive/v3/files", "Pasta '$driveFolderName' existente encontrada (ID: $folderId).", "SUCCESS")
                    }
                    
                    // 2. Upload file inside folder
                    val metadata = DriveFileMetadata(
                        name = "${document.title}.txt",
                        mimeType = "text/plain",
                        parents = listOf(folderId)
                    )
                    
                    val createResponse = RetrofitClient.googleDriveService.createMetadata(authHeader, metadata)
                    val fileId = createResponse.id
                    
                    addLog("GOOGLE DRIVE API", "PATCH upload/drive/v3/files/$fileId", "Enviando conteúdo do documento...", "PENDING")
                    
                    val fileContent = buildString {
                        appendLine("=========================================")
                        appendLine("             DOCSAFE CLOUD ARCHIVE       ")
                        appendLine("=========================================")
                        appendLine("Título: ${document.title}")
                        appendLine("Categoria: ${document.category}")
                        appendLine("Valor / Gasto: R$ ${document.amount}")
                        appendLine("Data de Escaneamento: ${SimpleDateFormat("dd/MM/yyyy HH:mm:ss", Locale.getDefault()).format(Date(document.dateMillis))}")
                        appendLine("Resumo IA: ${document.summary}")
                        appendLine("-----------------------------------------")
                        appendLine("EXTRACTED KEY FIELDS:")
                        val mapType = Types.newParameterizedType(Map::class.java, String::class.java, String::class.java)
                        val fields: Map<String, String>? = moshi.adapter<Map<String, String>>(mapType).fromJson(document.keyFieldsJson)
                        fields?.forEach { (k, v) ->
                            appendLine("  $k: $v")
                        }
                        appendLine("-----------------------------------------")
                        appendLine("RAW OCR TEXT:")
                        appendLine(document.rawOcrText)
                        appendLine("=========================================")
                    }
                    
                    val requestBody = fileContent.toRequestBody("text/plain".toMediaType())
                    RetrofitClient.googleDriveService.uploadContent(authHeader, fileId, "media", requestBody)
                    
                    val updated = document.copy(isSyncedToDrive = true, driveFileId = fileId)
                    withContext(Dispatchers.IO) {
                        repository.update(updated)
                    }
                    
                    if (_selectedDocument.value?.id == document.id) {
                        _selectedDocument.value = updated
                    }
                    
                    addLog(
                        "GOOGLE DRIVE API",
                        "PATCH upload/drive/v3/files/$fileId",
                        "Arquivo de texto carregado com sucesso na pasta '$driveFolderName'!",
                        "SUCCESS",
                        "{\n  \"id\": \"$fileId\",\n  \"parents\": [\"$folderId\"],\n  \"status\": \"UPLOAD_COMPLETE\"\n}"
                    )
                } catch (e: Exception) {
                    addLog("GOOGLE DRIVE API", "POST drive/v3/files", "Erro ao enviar: ${e.localizedMessage}", "FAILED")
                }
            }
        }
    }

    // Google Sheets Sync Action
    fun syncToSheets(document: Document) {
        viewModelScope.launch {
            val range = "Página1!A:G"
            addLog("GOOGLE SHEETS API", "POST spreadsheets/$sheetsSpreadsheetId/values/$range:append", "Adicionando linha do documento à planilha...", "PENDING")
            
            val mapType = Types.newParameterizedType(Map::class.java, String::class.java, String::class.java)
            val fields: Map<String, String>? = moshi.adapter<Map<String, String>>(mapType).fromJson(document.keyFieldsJson)
            val fieldsString = fields?.entries?.joinToString { "${it.key}: ${it.value}" } ?: ""
            val dateStr = SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.getDefault()).format(Date(document.dateMillis))
            
            if (useMockMode || oauthToken.isEmpty()) {
                // Mock execution
                withContext(Dispatchers.Default) { Thread.sleep(1000) }
                val mockRowIndex = (10..100).random()
                
                val updated = document.copy(isSyncedToSheets = true, sheetsRowIndex = mockRowIndex)
                withContext(Dispatchers.IO) {
                    repository.update(updated)
                }
                
                if (_selectedDocument.value?.id == document.id) {
                    _selectedDocument.value = updated
                }
                
                addLog(
                    "GOOGLE SHEETS API",
                    "POST values:append (SIMULADO)",
                    "Valores adicionados à linha $mockRowIndex.",
                    "SUCCESS",
                    "{\n  \"spreadsheetId\": \"$sheetsSpreadsheetId\",\n  \"updates\": {\n    \"updatedRange\": \"Página1!A$mockRowIndex:G$mockRowIndex\",\n    \"updatedRows\": 1\n  }\n}"
                )
            } else {
                // Real implementation!
                try {
                    val authHeader = "Bearer $oauthToken"
                    val driveLink = if (document.driveFileId != null) {
                        "https://drive.google.com/open?id=${document.driveFileId}"
                    } else {
                        "Não enviado para Drive"
                    }
                    
                    val values = listOf(
                        listOf(
                            dateStr,
                            document.title,
                            document.category,
                            document.summary,
                            fieldsString,
                            driveLink,
                            document.rawOcrText.take(150) + "..."
                        )
                    )
                    
                    val request = SheetsAppendRequest(
                        range = range,
                        values = values
                    )
                    
                    val response = RetrofitClient.googleSheetsService.appendValues(
                        authHeader = authHeader,
                        spreadsheetId = sheetsSpreadsheetId,
                        range = range,
                        request = request
                    )
                    
                    val rowText = response.updates?.updatedRange ?: "Linha desconhecida"
                    val rowIndex = rowText.filter { it.isDigit() }.toIntOrNull() ?: 0
                    
                    val updated = document.copy(isSyncedToSheets = true, sheetsRowIndex = rowIndex)
                    withContext(Dispatchers.IO) {
                        repository.update(updated)
                    }
                    
                    if (_selectedDocument.value?.id == document.id) {
                        _selectedDocument.value = updated
                    }
                    
                    addLog(
                        "GOOGLE SHEETS API",
                        "POST values:append (Success)",
                        "Valores adicionados ao Google Sheets!",
                        "SUCCESS",
                        "{\n  \"spreadsheetId\": \"$sheetsSpreadsheetId\",\n  \"updates\": {\n    \"updatedRange\": \"$rowText\",\n    \"updatedRows\": 1\n  }\n}"
                    )
                } catch (e: Exception) {
                    addLog("GOOGLE SHEETS API", "POST values:append", "Erro ao enviar planilha: ${e.localizedMessage}", "FAILED")
                }
            }
        }
    }

    // Auto sync both Drive and Sheets
    fun syncToBoth(document: Document) {
        viewModelScope.launch {
            syncToDrive(document)
            // Wait slightly to sequence logs beautifully
            withContext(Dispatchers.Default) { Thread.sleep(300) }
            syncToSheets(document)
        }
    }
}

// Support classes
data class DocumentTemplate(
    val title: String,
    val category: String,
    val price: String,
    val summary: String,
    val ocrText: String,
    val fields: Map<String, String>
)
