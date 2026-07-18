package com.example.ui

import android.graphics.Bitmap
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.result.launch
import android.provider.MediaStore
import android.net.Uri
import android.graphics.ImageDecoder
import android.os.Build
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.R
import com.example.data.Document
import com.squareup.moshi.Moshi
import com.squareup.moshi.Types
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import java.text.SimpleDateFormat
import java.util.*

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DocSafeApp(
    viewModel: DocSafeViewModel,
    navController: NavHostController = rememberNavController()
) {
    Scaffold(
        modifier = Modifier.fillMaxSize()
    ) { innerPadding ->
        NavHost(
            navController = navController,
            startDestination = "login",
            modifier = Modifier.padding(innerPadding)
        ) {
            composable("login") {
                LoginScreen(
                    viewModel = viewModel,
                    onLoginSuccess = {
                        navController.navigate("menu") {
                            popUpTo("login") { inclusive = true }
                        }
                    }
                )
            }

            composable("menu") {
                MenuScreen(
                    viewModel = viewModel,
                    onNavigateToScan = {
                        navController.navigate("scan")
                    },
                    onNavigateToDb = {
                        navController.navigate("dashboard")
                    },
                    onNavigateToSettings = {
                        navController.navigate("settings")
                    },
                    onLogout = {
                        viewModel.logout()
                        navController.navigate("login") {
                            popUpTo("menu") { inclusive = true }
                        }
                    }
                )
            }

            composable("dashboard") {
                DashboardScreen(
                    viewModel = viewModel,
                    onNavigateToDetails = { docId ->
                        navController.navigate("details/$docId")
                    },
                    onNavigateToScan = {
                        navController.navigate("scan")
                    },
                    onNavigateToSettings = {
                        navController.navigate("settings")
                    },
                    onNavigateBack = {
                        navController.popBackStack()
                    }
                )
            }

            composable(
                route = "details/{docId}",
                arguments = listOf(navArgument("docId") { type = NavType.IntType })
            ) { backStackEntry ->
                val docId = backStackEntry.arguments?.getInt("docId") ?: 0
                val docs by viewModel.documents.collectAsStateWithLifecycle()
                val currentDoc = docs.find { it.id == docId }
                
                LaunchedEffect(currentDoc) {
                    viewModel.selectDocument(currentDoc)
                }

                DocumentDetailsScreen(
                    viewModel = viewModel,
                    onNavigateBack = {
                        navController.popBackStack()
                    }
                )
            }

            composable("scan") {
                ScanScreen(
                    viewModel = viewModel,
                    onScanSuccess = { docId ->
                        navController.navigate("details/$docId") {
                            popUpTo("menu")
                        }
                    },
                    onNavigateBack = {
                        navController.popBackStack()
                    }
                )
            }

            composable("settings") {
                SettingsScreen(
                    viewModel = viewModel,
                    onNavigateBack = {
                        navController.popBackStack()
                    }
                )
            }
        }
    }
}

// ==========================================
// SCREEN: DASHBOARD / HOME
// ==========================================

@OptIn(ExperimentalMaterial3Api::class, androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
fun DashboardScreen(
    viewModel: DocSafeViewModel,
    onNavigateToDetails: (Int) -> Unit,
    onNavigateToScan: () -> Unit,
    onNavigateToSettings: () -> Unit,
    onNavigateBack: () -> Unit
) {
    val documents by viewModel.documents.collectAsStateWithLifecycle()
    val dashboardData by viewModel.dashboardData.collectAsStateWithLifecycle()
    val widgetVisibility by viewModel.widgetVisibility.collectAsStateWithLifecycle()
    val widgetOrder by viewModel.widgetOrder.collectAsStateWithLifecycle()

    var searchQuery by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf("Todos") }
    var showCustomizeDialog by remember { mutableStateOf(false) }

    // Filter documents based on query and selected category
    val filteredDocs = documents.filter { doc ->
        val matchesSearch = doc.title.contains(searchQuery, ignoreCase = true) ||
                doc.summary.contains(searchQuery, ignoreCase = true) ||
                doc.rawOcrText.contains(searchQuery, ignoreCase = true)
        
        val matchesCategory = selectedCategory == "Todos" || doc.category.equals(selectedCategory, ignoreCase = true)
        
        matchesSearch && matchesCategory
    }

    val categories = listOf("Todos", "Água", "Energia", "Internet", "Contratos", "Saúde", "Garantia", "Identidade", "Outros")

    Box(modifier = Modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = 88.dp)
        ) {
            // FIXED HEADER AND SEARCH BAR (LAYPERSON FRIENDLY)
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(
                                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f),
                                    MaterialTheme.colorScheme.background
                                )
                            )
                        )
                        .padding(16.dp)
                ) {
                    Column {
                        // Header with Customize Button and Title
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                IconButton(
                                    onClick = onNavigateBack,
                                    modifier = Modifier.background(MaterialTheme.colorScheme.surfaceVariant, CircleShape)
                                ) {
                                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Voltar ao Menu")
                                }
                                Column {
                                    Text(
                                        text = "Documentos",
                                        style = MaterialTheme.typography.headlineMedium.copy(
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.onBackground
                                        )
                                    )
                                    Text(
                                        text = "Consulte e filtre seus arquivos",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                IconButton(
                                    onClick = { showCustomizeDialog = true },
                                    modifier = Modifier.background(MaterialTheme.colorScheme.surfaceVariant, CircleShape)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.DashboardCustomize,
                                        contentDescription = "Personalizar Painel",
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                }
                                IconButton(
                                    onClick = onNavigateToSettings,
                                    modifier = Modifier
                                        .background(MaterialTheme.colorScheme.surfaceVariant, CircleShape)
                                        .testTag("settings_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Settings,
                                        contentDescription = "Configurações",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(16.dp))

                        // Visual Search Bar
                        OutlinedTextField(
                            value = searchQuery,
                            onValueChange = { searchQuery = it },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("search_input"),
                            placeholder = { Text("🔍 Pesquisar documentos...") },
                            trailingIcon = {
                                if (searchQuery.isNotEmpty()) {
                                    IconButton(onClick = { searchQuery = "" }) {
                                        Icon(Icons.Default.Close, contentDescription = "Limpar busca")
                                    }
                                }
                            },
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            colors = TextFieldDefaults.colors(
                                focusedContainerColor = MaterialTheme.colorScheme.surface,
                                unfocusedContainerColor = MaterialTheme.colorScheme.surface
                            )
                        )

                        Spacer(modifier = Modifier.height(12.dp))

                        // Quick Horizontal Category Chips
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            contentPadding = PaddingValues(bottom = 4.dp)
                        ) {
                            items(categories) { category ->
                                val isSelected = selectedCategory == category
                                FilterChip(
                                    selected = isSelected,
                                    onClick = { selectedCategory = category },
                                    label = { Text(category) },
                                    leadingIcon = {
                                        val icon = getCategoryIcon(category)
                                        Icon(
                                            imageVector = icon,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    },
                                    modifier = Modifier.testTag("category_chip_${category.lowercase()}"),
                                    shape = RoundedCornerShape(20.dp)
                                )
                            }
                        }
                    }
                }
            }

            // QUICK HIGH-CONTRAST NEW DOCUMENT TRIGGER BUTTON
            item {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp)
                        .clickable { onNavigateToScan() },
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primary),
                    shape = RoundedCornerShape(16.dp),
                    elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .background(MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.2f), CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.AddPhotoAlternate,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onPrimary,
                                modifier = Modifier.size(24.dp)
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Novo Documento",
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onPrimary
                            )
                            Text(
                                text = "Digitalize recibos, faturas, RGs ou contratos instantaneamente.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.8f)
                            )
                        }
                        Icon(
                            imageVector = Icons.Default.ChevronRight,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimary
                        )
                    }
                }
            }

            // DYNAMIC RENDERING OF USER CUSTOMIZED SECTIONS (ORDERED & SHOW/HIDE ENABLED)
            widgetOrder.forEach { widgetKey ->
                val isVisible = widgetVisibility[widgetKey] ?: true
                if (isVisible) {
                    when (widgetKey) {
                        "Alertas" -> {
                            item {
                                DashboardAlertsSection(alerts = dashboardData.alerts)
                            }
                        }
                        "Resumo" -> {
                            item {
                                DashboardCardsGridSection(data = dashboardData)
                            }
                        }
                        "Gráficos" -> {
                            item {
                                DashboardChartsSection(data = dashboardData)
                            }
                        }
                        "Financeiro" -> {
                            item {
                                DashboardFinancialSection(metrics = dashboardData.financialMetrics)
                            }
                        }
                        "Recentes" -> {
                            item {
                                DashboardRecentDocumentsSection(
                                    documents = filteredDocs.take(5),
                                    onNavigateToDetails = onNavigateToDetails,
                                    viewModel = viewModel
                                )
                            }
                        }
                        "Atividades" -> {
                            item {
                                DashboardRecentActivitiesSection(activities = dashboardData.recentActivities)
                            }
                        }
                        "Timeline" -> {
                            item {
                                DashboardTimelineSection(
                                    timelineGroups = dashboardData.timelineGroups,
                                    onNavigateToDetails = onNavigateToDetails
                                )
                            }
                        }
                        "Estatísticas" -> {
                            item {
                                DashboardStatisticsSection(stats = dashboardData.generalStats)
                            }
                        }
                    }
                }
            }
        }

        // FLOATING ACTION BUTTON (ALWAYS VISIBLE TRADITIONAL TRIGGER)
        FloatingActionButton(
            onClick = onNavigateToScan,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(24.dp)
                .testTag("add_doc_fab"),
            containerColor = MaterialTheme.colorScheme.secondaryContainer,
            contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
            shape = RoundedCornerShape(16.dp)
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.QrCodeScanner,
                    contentDescription = "Escanear por IA"
                )
                Text(
                    text = "Escanear",
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }

    // CUSTOMIZE WIDGET PERSONALIZATION DIALOG
    if (showCustomizeDialog) {
        AlertDialog(
            onDismissRequest = { showCustomizeDialog = false },
            title = {
                Column {
                    Text("⚙️ Ajustar Painel", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
                    Text(
                        "Oculte ou altere a ordem dos módulos do aplicativo de acordo com sua preferência.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            },
            text = {
                Box(modifier = Modifier.heightIn(max = 400.dp)) {
                    LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(widgetOrder) { key ->
                            val visible = widgetVisibility[key] ?: true
                            Card(
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        // Move controls
                                        IconButton(
                                            onClick = { viewModel.moveWidgetUp(key) },
                                            enabled = widgetOrder.indexOf(key) > 0,
                                            modifier = Modifier.size(32.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.ArrowUpward,
                                                contentDescription = "Mover para Cima",
                                                modifier = Modifier.size(16.dp)
                                            )
                                        }
                                        IconButton(
                                            onClick = { viewModel.moveWidgetDown(key) },
                                            enabled = widgetOrder.indexOf(key) < widgetOrder.size - 1,
                                            modifier = Modifier.size(32.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.ArrowDownward,
                                                contentDescription = "Mover para Baixo",
                                                modifier = Modifier.size(16.dp)
                                            )
                                        }
                                        
                                        Spacer(modifier = Modifier.width(4.dp))
                                        
                                        Text(
                                            text = when(key) {
                                                "Alertas" -> "⚠️ Alertas Inteligentes"
                                                "Resumo" -> "📊 Resumo de Contas"
                                                "Gráficos" -> "📈 Gráficos do Mês"
                                                "Financeiro" -> "💰 Painel de Despesas"
                                                "Recentes" -> "📂 Arquivos Recentes"
                                                "Atividades" -> "⏱️ Atividades do Sistema"
                                                "Timeline" -> "📅 Linha do Tempo"
                                                else -> "📋 Estatísticas Gerais"
                                            },
                                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold)
                                        )
                                    }
                                    
                                    Switch(
                                        checked = visible,
                                        onCheckedChange = { viewModel.toggleWidgetVisibility(key) },
                                        thumbContent = if (visible) {
                                            {
                                                Icon(
                                                    imageVector = Icons.Default.Check,
                                                    contentDescription = null,
                                                    modifier = Modifier.size(SwitchDefaults.IconSize),
                                                )
                                            }
                                        } else null
                                    )
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                Button(onClick = { showCustomizeDialog = false }) {
                    Text("Concluído")
                }
            }
        )
    }
}

// ==========================================
// SUBSECTION COMPOSABLES FOR DASHBOARD WIDGETS
// ==========================================

@Composable
fun DashboardAlertsSection(alerts: List<com.example.analytics.SmartAlert>) {
    if (alerts.isEmpty()) return
    Column(modifier = Modifier.padding(16.dp)) {
        Text(
            text = "⚠️ Alertas Inteligentes",
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
            color = MaterialTheme.colorScheme.onBackground
        )
        Spacer(modifier = Modifier.height(8.dp))
        
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            alerts.forEach { alert ->
                val cardColor = when(alert.type) {
                    com.example.analytics.AlertType.WARNING -> MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.5f)
                    com.example.analytics.AlertType.INFO -> MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.5f)
                    com.example.analytics.AlertType.SUCCESS -> Color(0xFFE8F5E9)
                }
                val textColor = when(alert.type) {
                    com.example.analytics.AlertType.WARNING -> MaterialTheme.colorScheme.onErrorContainer
                    com.example.analytics.AlertType.INFO -> MaterialTheme.colorScheme.onTertiaryContainer
                    com.example.analytics.AlertType.SUCCESS -> Color(0xFF2E7D32)
                }
                val icon = when(alert.iconName) {
                    "card_membership" -> Icons.Default.CardMembership
                    "gavel" -> Icons.Default.Gavel
                    "electric_bolt" -> Icons.Default.ElectricBolt
                    else -> Icons.Default.CloudDone
                }
                
                Card(
                    colors = CardDefaults.cardColors(containerColor = cardColor),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(
                            imageVector = icon,
                            contentDescription = null,
                            tint = textColor,
                            modifier = Modifier.size(24.dp)
                        )
                        Text(
                            text = alert.message,
                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = textColor,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun DashboardCardsGridSection(data: com.example.analytics.DashboardData) {
    Column(modifier = Modifier.padding(16.dp)) {
        Text(
            text = "📊 Resumo Geral",
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
            color = MaterialTheme.colorScheme.onBackground
        )
        Spacer(modifier = Modifier.height(8.dp))
        
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
            DashboardHeroCard(
                title = "Total de Documentos",
                value = data.totalDocuments.toString(),
                description = "Documentos guardados",
                icon = Icons.Default.Source,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.weight(1f)
            )
            DashboardHeroCard(
                title = "Espaço Utilizado",
                value = "${data.usedSpaceGb} GB",
                description = "Limite de 15 GB",
                icon = Icons.Default.CloudQueue,
                color = MaterialTheme.colorScheme.secondary,
                modifier = Modifier.weight(1f)
            )
        }
        
        Spacer(modifier = Modifier.height(12.dp))
        
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
            DashboardHeroCard(
                title = "Último Upload",
                value = data.lastUploadTime,
                description = "Data do envio mais recente",
                icon = Icons.Default.History,
                color = MaterialTheme.colorScheme.tertiary,
                modifier = Modifier.weight(1f)
            )
            DashboardHeroCard(
                title = "Categorias Ativas",
                value = data.totalCategoriesCount.toString(),
                description = "Tipos cadastrados",
                icon = Icons.Default.FolderOpen,
                color = Color(0xFF673AB7),
                modifier = Modifier.weight(1f)
            )
        }
        
        Spacer(modifier = Modifier.height(12.dp))
        
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
            DashboardHeroCard(
                title = "Enviados Este Mês",
                value = "+${data.uploadsThisMonthCount}",
                description = "No mês atual",
                icon = Icons.Default.TrendingUp,
                color = Color(0xFF4CAF50),
                modifier = Modifier.weight(1f)
            )
            DashboardHeroCard(
                title = "Enviados Hoje",
                value = "+${data.uploadsTodayCount}",
                description = "Nas últimas 24 horas",
                icon = Icons.Default.Today,
                color = Color(0xFFE91E63),
                modifier = Modifier.weight(1f)
            )
        }

        Spacer(modifier = Modifier.height(12.dp))

        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
            DashboardHeroCard(
                title = "Favoritos Estrela",
                value = data.favoriteDocuments.size.toString(),
                description = "Fixados de acesso rápido",
                icon = Icons.Default.Star,
                color = Color(0xFFFFB300),
                modifier = Modifier.weight(1f)
            )
            DashboardHeroCard(
                title = "Sincronizados Cloud",
                value = "${data.uploadsYearCount} docs",
                description = "Enviados neste ano",
                icon = Icons.Default.Sync,
                color = Color(0xFF00ACC1),
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
fun DashboardHeroCard(
    title: String,
    value: String,
    description: String,
    icon: ImageVector,
    color: Color,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .background(color.copy(alpha = 0.1f), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = color,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
            Spacer(modifier = Modifier.height(12.dp))
            Text(
                text = value,
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = title,
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = description,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
fun DashboardChartsSection(data: com.example.analytics.DashboardData) {
    Column(
        modifier = Modifier.padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Text(
            text = "📊 Gráficos Analíticos",
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
            color = MaterialTheme.colorScheme.onBackground
        )
        
        // Chart 4: Storage usage progress gauge (Renders outstanding space)
        StorageUsageGauge(usedSpace = data.usedSpaceGb, totalSpace = data.totalSpaceGb)

        // Chart 1: Monthly uploads
        MonthlyUploadsChart(data = data.monthlyUploads)

        // Chart 2: Category Pie/Donut Chart
        if (data.categoryDistribution.isNotEmpty()) {
            CategoryDistributionChart(data = data.categoryDistribution)
        }

        // Chart 3: Continuous timeline evolution growth curve
        TimelineEvolutionChart(data = data.timelineEvolution)

        // Chart 5: Category items counts horizontal bar chart
        if (data.categoryDistribution.isNotEmpty()) {
            CategoryCountsHorizontalChart(data = data.categoryDistribution)
        }
    }
}

// ----------------------------------------------------
// DETAILED NATIVE CANVAS GRAPH DRAWING COMPOSABLES
// ----------------------------------------------------

@Composable
fun MonthlyUploadsChart(data: List<com.example.analytics.MonthlyUploadCount>) {
    val maxCount = (data.maxOfOrNull { it.count } ?: 1).coerceAtLeast(1)
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text("📈 Uploads Mensais", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
            Text("Total de documentos enviados por mês", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(modifier = Modifier.height(16.dp))
            Canvas(modifier = Modifier.fillMaxWidth().height(150.dp)) {
                val width = size.width
                val height = size.height
                val padding = 12.dp.toPx()
                val barWidth = (width - padding * 2) / (data.size * 2 - 1)
                
                data.forEachIndexed { index, item ->
                    val barHeight = (item.count.toFloat() / maxCount) * (height - 30.dp.toPx())
                    val x = padding + index * barWidth * 2
                    val y = height - barHeight - 10.dp.toPx()
                    
                    // Elegant bar with rounded gradient
                    drawRoundRect(
                        brush = Brush.verticalGradient(
                            colors = listOf(Color(0xFF673AB7), Color(0xFF03DAC6))
                        ),
                        topLeft = androidx.compose.ui.geometry.Offset(x, y),
                        size = androidx.compose.ui.geometry.Size(barWidth, barHeight),
                        cornerRadius = androidx.compose.ui.geometry.CornerRadius(6.dp.toPx(), 6.dp.toPx())
                    )
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                data.forEach { item ->
                    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.width(50.dp)) {
                        Text(item.monthName.take(3), style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                        Text("+${item.count}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

@Composable
fun CategoryDistributionChart(data: List<com.example.analytics.CategoryShare>) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text("🥧 Divisão de Categorias", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
            Text("Sua proporção de armazenamento por tipo", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(modifier = Modifier.height(16.dp))
            
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Circular Ring Canvas
                Box(modifier = Modifier.size(120.dp), contentAlignment = Alignment.Center) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        var startAngle = 0f
                        data.forEach { share ->
                            val sweepAngle = (share.percentage / 100f) * 360f
                            drawArc(
                                color = Color(android.graphics.Color.parseColor(share.colorHex)),
                                startAngle = startAngle,
                                sweepAngle = sweepAngle,
                                useCenter = false,
                                style = Stroke(width = 16.dp.toPx())
                            )
                            startAngle += sweepAngle
                        }
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("Pastas", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text("${data.size}", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    }
                }
                
                Spacer(modifier = Modifier.width(16.dp))
                
                // Legends List
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    data.take(5).forEach { share ->
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Box(
                                modifier = Modifier
                                    .size(10.dp)
                                    .background(Color(android.graphics.Color.parseColor(share.colorHex)), CircleShape)
                            )
                            Text(
                                text = "${share.categoryName}: ${share.percentage}%",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun TimelineEvolutionChart(data: List<com.example.analytics.TimelinePoint>) {
    val maxVal = (data.maxOfOrNull { it.count } ?: 1).coerceAtLeast(1)
    val minVal = (data.minOfOrNull { it.count } ?: 0).coerceAtMost(maxVal - 1).coerceAtLeast(0)
    val diff = (maxVal - minVal).coerceAtLeast(1)

    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text("📅 Linha do Tempo", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
            Text("Evolução do crescimento de armazenamento", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(modifier = Modifier.height(16.dp))
            
            Canvas(modifier = Modifier.fillMaxWidth().height(120.dp)) {
                val width = size.width
                val height = size.height
                val padding = 16.dp.toPx()
                val stepX = (width - padding * 2) / (data.size - 1).coerceAtLeast(1)
                
                val points = data.mapIndexed { index, item ->
                    val x = padding + index * stepX
                    val normalizedY = (item.count.toFloat() - minVal) / diff
                    val y = height - padding - normalizedY * (height - padding * 2)
                    androidx.compose.ui.geometry.Offset(x, y)
                }
                
                // Draw spline lines
                val path = Path().apply {
                    if (points.isNotEmpty()) {
                        moveTo(points[0].x, points[0].y)
                        for (i in 1 until points.size) {
                            lineTo(points[i].x, points[i].y)
                        }
                    }
                }
                
                drawPath(
                    path = path,
                    color = Color(0xFF3F51B5),
                    style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round)
                )
                
                // Draw glowing dots
                points.forEach { point ->
                    drawCircle(
                        color = Color(0xFF00BCD4),
                        radius = 5.dp.toPx(),
                        center = point
                    )
                    drawCircle(
                        color = Color.White,
                        radius = 2.dp.toPx(),
                        center = point
                    )
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                data.forEach { point ->
                    Text(
                        text = point.label,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
fun StorageUsageGauge(usedSpace: Double, totalSpace: Double) {
    val pct = ((usedSpace / totalSpace) * 100).toInt()
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text("📂 Espaço Utilizado", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
            Text("Capacidade total ocupada nos servidores na nuvem", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(modifier = Modifier.height(16.dp))
            
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(20.dp)
            ) {
                // Ring indicator gauge
                Box(modifier = Modifier.size(80.dp), contentAlignment = Alignment.Center) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        drawArc(
                            color = Color.LightGray.copy(alpha = 0.3f),
                            startAngle = 135f,
                            sweepAngle = 270f,
                            useCenter = false,
                            style = Stroke(width = 8.dp.toPx(), cap = StrokeCap.Round)
                        )
                        drawArc(
                            color = if (pct > 80) Color(0xFFFF5252) else Color(0xFF4CAF50),
                            startAngle = 135f,
                            sweepAngle = (pct.toFloat() / 100f) * 270f,
                            useCenter = false,
                            style = Stroke(width = 8.dp.toPx(), cap = StrokeCap.Round)
                        )
                    }
                    Text("$pct%", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
                }
                
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text("Armazenamento em Nuvem", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text("$usedSpace GB em uso", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
                    Text("Limite máximo: $totalSpace GB", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f))
                    
                    val remaining = String.format(Locale.getDefault(), "%.1f GB restantes livres", totalSpace - usedSpace)
                    Text(remaining, style = MaterialTheme.typography.labelSmall, color = Color(0xFF2E7D32), fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
fun CategoryCountsHorizontalChart(data: List<com.example.analytics.CategoryShare>) {
    val maxCount = (data.maxOfOrNull { it.count } ?: 1).coerceAtLeast(1)
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text("📊 Uploads por Categoria", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
            Text("Documentos cadastrados por tipo", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(modifier = Modifier.height(16.dp))
            
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                data.take(5).forEach { item ->
                    val ratio = item.count.toFloat() / maxCount
                    Column {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(item.categoryName, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                            Text("${item.count} itens", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(8.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.05f))
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxHeight()
                                    .fillMaxWidth(ratio)
                                    .clip(CircleShape)
                                    .background(Color(android.graphics.Color.parseColor(item.colorHex)))
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun DashboardFinancialSection(metrics: com.example.analytics.FinancialMetrics) {
    Column(modifier = Modifier.padding(16.dp)) {
        Text(
            text = "💰 Dashboard Financeiro",
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
            color = MaterialTheme.colorScheme.onBackground
        )
        Text(
            text = "Acompanhe e controle suas contas e despesas básicas domésticas",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(bottom = 8.dp)
        )
        
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            shape = RoundedCornerShape(16.dp),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                FinancialCounterRow(title = "Contas de Água", count = metrics.waterCount, icon = Icons.Default.WaterDrop, color = Color(0xFF2196F3))
                FinancialCounterRow(title = "Contas de Energia", count = metrics.energyCount, icon = Icons.Default.ElectricBolt, color = Color(0xFFFFC107))
                FinancialCounterRow(title = "Notas Fiscais", count = metrics.invoiceCount, icon = Icons.Default.ReceiptLong, color = Color(0xFF4CAF50))
                FinancialCounterRow(title = "Contratos Cadastrados", count = metrics.contractCount, icon = Icons.Default.Article, color = Color(0xFF9C27B0))
                FinancialCounterRow(title = "Termos de Garantia", count = metrics.warrantyCount, icon = Icons.Default.Gavel, color = Color(0xFF00BCD4))
            }
        }
    }
}

@Composable
fun FinancialCounterRow(title: String, count: Int, icon: ImageVector, color: Color) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .background(color.copy(alpha = 0.1f), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(imageVector = icon, contentDescription = null, tint = color, modifier = Modifier.size(18.dp))
            }
            Text(text = title, style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold))
        }
        
        Box(
            modifier = Modifier
                .background(MaterialTheme.colorScheme.primaryContainer, RoundedCornerShape(12.dp))
                .padding(horizontal = 12.dp, vertical = 4.dp)
        ) {
            Text(
                text = count.toString(),
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onPrimaryContainer
            )
        }
    }
}

@Composable
fun DashboardRecentDocumentsSection(
    documents: List<Document>,
    onNavigateToDetails: (Int) -> Unit,
    viewModel: DocSafeViewModel
) {
    Column(modifier = Modifier.padding(16.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "📂 Documentos Recentes",
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onBackground
            )
            if (documents.size > 2) {
                Text(
                    text = "Ver Todos (${documents.size})",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.Bold
                )
            }
        }
        Spacer(modifier = Modifier.height(8.dp))
        
        if (documents.isEmpty()) {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = "Nenhum documento recente cadastrado.",
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(16.dp),
                    textAlign = TextAlign.Center
                )
            }
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                documents.forEach { doc ->
                    DashboardRecentDocumentCard(
                        doc = doc,
                        onClick = { onNavigateToDetails(doc.id) },
                        onFavoriteToggle = { viewModel.toggleFavorite(doc) }
                    )
                }
            }
        }
    }
}

@Composable
fun DashboardRecentDocumentCard(
    doc: Document,
    onClick: () -> Unit,
    onFavoriteToggle: () -> Unit
) {
    val categoryColors = getCategoryColors(doc.category)
    val dateStr = SimpleDateFormat("dd/MM/yyyy", Locale.getDefault()).format(Date(doc.dateMillis))
    
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() }
            .testTag("document_card_${doc.id}"),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Simulated visual Thumbnail
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .background(categoryColors.first, RoundedCornerShape(10.dp)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = getCategoryIcon(doc.category),
                    contentDescription = null,
                    tint = categoryColors.second,
                    modifier = Modifier.size(20.dp)
                )
            }
            
            // Name, Category, Provider/Fields
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = doc.title,
                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = doc.category,
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = categoryColors.second
                    )
                    Text(
                        text = "•",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
                    )
                    Text(
                        text = dateStr,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            
            Row(verticalAlignment = Alignment.CenterVertically) {
                // Favorite Toggle Star
                IconButton(onClick = onFavoriteToggle) {
                    Icon(
                        imageVector = if (doc.isFavorite) Icons.Default.Star else Icons.Default.StarBorder,
                        contentDescription = "Favorito",
                        tint = if (doc.isFavorite) Color(0xFFFFC107) else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)
                    )
                }
                
                Icon(
                    imageVector = Icons.Default.ChevronRight,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
                )
            }
        }
    }
}

@Composable
fun DashboardRecentActivitiesSection(activities: List<com.example.analytics.ActivityItem>) {
    Column(modifier = Modifier.padding(16.dp)) {
        Text(
            text = "⏱️ Atividades Recentes",
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
            color = MaterialTheme.colorScheme.onBackground
        )
        Spacer(modifier = Modifier.height(8.dp))
        
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            shape = RoundedCornerShape(16.dp),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                activities.forEach { act ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        // Colored status icon
                        val (icon, color) = when(act.type) {
                            com.example.analytics.ActivityType.UPLOAD -> Pair(Icons.Default.Upload, Color(0xFF4CAF50))
                            com.example.analytics.ActivityType.SHARE -> Pair(Icons.Default.Share, Color(0xFF2196F3))
                            com.example.analytics.ActivityType.DELETE -> Pair(Icons.Default.DeleteForever, Color(0xFFFF5252))
                            com.example.analytics.ActivityType.UPDATE -> Pair(Icons.Default.Edit, Color(0xFFFFC107))
                        }
                        
                        Box(
                            modifier = Modifier
                                .size(32.dp)
                                .background(color.copy(alpha = 0.1f), CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(imageVector = icon, contentDescription = null, tint = color, modifier = Modifier.size(16.dp))
                        }
                        
                        Column(modifier = Modifier.weight(1f)) {
                            Text(text = act.title, style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold))
                            Text(text = act.subtitle, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        
                        Text(
                            text = act.timeLabel,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun DashboardTimelineSection(
    timelineGroups: List<com.example.analytics.TimelineGroup>,
    onNavigateToDetails: (Int) -> Unit
) {
    if (timelineGroups.isEmpty()) return
    Column(modifier = Modifier.padding(16.dp)) {
        Text(
            text = "📅 Linha do Tempo Inteligente",
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
            color = MaterialTheme.colorScheme.onBackground
        )
        Text(
            text = "Seus arquivos ordenados automaticamente pelo período de envio",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(bottom = 8.dp)
        )
        
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            timelineGroups.forEach { group ->
                Column {
                    // Period Heading
                    Text(
                        text = group.title,
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(vertical = 4.dp)
                    )
                    
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                    ) {
                        Column {
                            group.documents.forEachIndexed { idx, doc ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { onNavigateToDetails(doc.id) }
                                        .padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    Icon(
                                        imageVector = getCategoryIcon(doc.category),
                                        contentDescription = null,
                                        tint = getCategoryColors(doc.category).second,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Text(
                                        text = doc.title,
                                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                        modifier = Modifier.weight(1f),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Icon(
                                        imageVector = Icons.Default.ChevronRight,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
                                    )
                                }
                                if (idx < group.documents.size - 1) {
                                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun DashboardStatisticsSection(stats: com.example.analytics.GeneralStats) {
    Column(modifier = Modifier.padding(16.dp)) {
        Text(
            text = "📋 Estatísticas de Uso",
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
            color = MaterialTheme.colorScheme.onBackground
        )
        Spacer(modifier = Modifier.height(8.dp))
        
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            shape = RoundedCornerShape(16.dp),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    StatMetricLabel(label = "Total de PDFs", value = stats.totalPdf.toString(), modifier = Modifier.weight(1f))
                    StatMetricLabel(label = "Imagens Lidas", value = stats.totalImages.toString(), modifier = Modifier.weight(1f))
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    StatMetricLabel(label = "Processados por IA", value = stats.totalOcrProcessed.toString(), modifier = Modifier.weight(1f))
                    StatMetricLabel(label = "Compartilhados", value = stats.totalShared.toString(), modifier = Modifier.weight(1f))
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    StatMetricLabel(label = "Média de Uploads/Mês", value = "${stats.monthlyAverage} arquivos", modifier = Modifier.weight(1f))
                    StatMetricLabel(label = "Média de Uploads/Semana", value = "${stats.weeklyAverage} arquivos", modifier = Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
fun StatMetricLabel(label: String, value: String, modifier: Modifier = Modifier) {
    Column(modifier = modifier) {
        Text(text = label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(text = value, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold), color = MaterialTheme.colorScheme.onSurface)
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun DocumentItemCard(
    doc: Document,
    onCardClick: () -> Unit,
    onDeleteClick: () -> Unit
) {
    var showDeleteDialog by remember { mutableStateOf(false) }

    if (showDeleteDialog) {
        AlertDialog(
            onDismissRequest = { showDeleteDialog = false },
            title = { Text("Excluir Documento") },
            text = { Text("Tem certeza que deseja excluir o documento '${doc.title}' de forma definitiva?") },
            confirmButton = {
                TextButton(onClick = {
                    onDeleteClick()
                    showDeleteDialog = false
                }) {
                    Text("Excluir", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteDialog = false }) {
                    Text("Cancelar")
                }
            }
        )
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp)
            .combinedClickable(
                onClick = onCardClick,
                onLongClick = { showDeleteDialog = true }
            )
            .testTag("document_card_${doc.id}"),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            // Header Row: Category Badge + Cloud Icons
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Category Tag
                val categoryColors = getCategoryColors(doc.category)
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(categoryColors.first)
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = when(doc.category) {
                            "Receipt" -> "Recibo"
                            "Invoice" -> "Fatura"
                            "Contract" -> "Contrato"
                            "Identity" -> "Identidade"
                            else -> "Outro"
                        },
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontWeight = FontWeight.SemiBold,
                            color = categoryColors.second
                        )
                    )
                }

                // Sync Badges
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    // Supabase Storage Cloud Status
                    if (doc.supabaseStorageUrl != null) {
                        Icon(
                            imageVector = Icons.Default.CloudSync,
                            contentDescription = "Supabase Storage Status",
                            tint = Color(0xFF3ECF8E), // Supabase Teal Green!
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    // Google Drive Status
                    Icon(
                        imageVector = if (doc.isSyncedToDrive) Icons.Default.CloudDone else Icons.Default.CloudQueue,
                        contentDescription = "Drive Sync Status",
                        tint = if (doc.isSyncedToDrive) Color(0xFF2E7D32) else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
                        modifier = Modifier.size(18.dp)
                    )
                    // Google Sheets Status
                    Icon(
                        imageVector = if (doc.isSyncedToSheets) Icons.Default.TableChart else Icons.Default.TableChart,
                        contentDescription = "Sheets Sync Status",
                        tint = if (doc.isSyncedToSheets) Color(0xFF1E88E5) else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Document Title
            Text(
                text = doc.title,
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )

            // Document Date
            val dateStr = SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.getDefault()).format(Date(doc.dateMillis))
            Text(
                text = "Escaneado em: $dateStr",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
                modifier = Modifier.padding(vertical = 2.dp)
            )

            Spacer(modifier = Modifier.height(8.dp))

            // AI Summary
            Text(
                text = doc.summary,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )

            // Footer info
            if (doc.isSyncedToDrive || doc.isSyncedToSheets) {
                Spacer(modifier = Modifier.height(12.dp))
                Divider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                Spacer(modifier = Modifier.height(8.dp))
                
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Default.CheckCircleOutline,
                        contentDescription = null,
                        tint = Color(0xFF2E7D32),
                        modifier = Modifier.size(14.dp)
                    )
                    val syncText = buildString {
                        if (doc.isSyncedToDrive) append("Salvo no Drive")
                        if (doc.isSyncedToDrive && doc.isSyncedToSheets) append(" & ")
                        if (doc.isSyncedToSheets) append("Listado no Sheets (Linha #${doc.sheetsRowIndex})")
                    }
                    Text(
                        text = syncText,
                        style = MaterialTheme.typography.labelSmall,
                        color = Color(0xFF2E7D32)
                    )
                }
            }
        }
    }
}

// ==========================================
// SCREEN: DOCUMENT DETAILS
// ==========================================

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DocumentDetailsScreen(
    viewModel: DocSafeViewModel,
    onNavigateBack: () -> Unit
) {
    val document by viewModel.selectedDocument.collectAsStateWithLifecycle()
    val isMockMode = viewModel.useMockMode
    val context = LocalContext.current

    if (document == null) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator()
        }
        return
    }

    val doc = document!!

    // Parse the fields
    val moshi = Moshi.Builder().addLast(KotlinJsonAdapterFactory()).build()
    val mapType = Types.newParameterizedType(Map::class.java, String::class.java, String::class.java)
    val fieldsMap: Map<String, String> = remember(doc.keyFieldsJson) {
        try {
            moshi.adapter<Map<String, String>>(mapType).fromJson(doc.keyFieldsJson) ?: emptyMap()
        } catch (e: Exception) {
            emptyMap()
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Visualizar Documento") },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Voltar")
                    }
                },
                actions = {
                    var showEditDialog by remember { mutableStateOf(false) }
                    var showDeleteAlert by remember { mutableStateOf(false) }

                    IconButton(onClick = { showEditDialog = true }) {
                        Icon(
                            imageVector = Icons.Default.Edit,
                            contentDescription = "Editar",
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }

                    IconButton(onClick = { showDeleteAlert = true }) {
                        Icon(
                            imageVector = Icons.Default.Delete,
                            contentDescription = "Excluir",
                            tint = MaterialTheme.colorScheme.error
                        )
                    }

                    if (showEditDialog) {
                        var editTitle by remember { mutableStateOf(doc.title) }
                        var editCategory by remember { mutableStateOf(doc.category) }
                        
                        val sdf = SimpleDateFormat("dd/MM/yyyy", Locale.getDefault())
                        var editDateStr by remember { mutableStateOf(sdf.format(Date(doc.dateMillis))) }
                        var editAmountStr by remember { mutableStateOf(doc.amount.toString()) }
                        var editSummary by remember { mutableStateOf(doc.summary) }
                        var editOcrText by remember { mutableStateOf(doc.rawOcrText) }
                        var parseError by remember { mutableStateOf<String?>(null) }

                        AlertDialog(
                            onDismissRequest = { showEditDialog = false },
                            title = { Text("Editar Metadados (Correção)") },
                            text = {
                                Column(
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier.verticalScroll(rememberScrollState())
                                ) {
                                    Text(
                                        "Caso a Inteligência Artificial não tenha preenchido os dados corretamente, você pode corrigi-los manualmente abaixo.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    
                                    OutlinedTextField(
                                        value = editTitle,
                                        onValueChange = { editTitle = it },
                                        label = { Text("Título do Documento") },
                                        modifier = Modifier.fillMaxWidth()
                                    )

                                    OutlinedTextField(
                                        value = editCategory,
                                        onValueChange = { editCategory = it },
                                        label = { Text("Categoria (ex: Água, Energia, Contratos)") },
                                        modifier = Modifier.fillMaxWidth()
                                    )

                                    OutlinedTextField(
                                        value = editDateStr,
                                        onValueChange = { editDateStr = it; parseError = null },
                                        label = { Text("Data (formato Dia/Mês/Ano)") },
                                        placeholder = { Text("Ex: 15/07/2026") },
                                        isError = parseError != null,
                                        modifier = Modifier.fillMaxWidth()
                                    )

                                    OutlinedTextField(
                                        value = editAmountStr,
                                        onValueChange = { editAmountStr = it },
                                        label = { Text("Valor / Gasto (R$)") },
                                        placeholder = { Text("Ex: 152.40") },
                                        keyboardOptions = KeyboardOptions(keyboardType = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Number).keyboardType),
                                        modifier = Modifier.fillMaxWidth()
                                    )

                                    OutlinedTextField(
                                        value = editSummary,
                                        onValueChange = { editSummary = it },
                                        label = { Text("Resumo do Documento") },
                                        modifier = Modifier.fillMaxWidth(),
                                        maxLines = 3
                                    )

                                    OutlinedTextField(
                                        value = editOcrText,
                                        onValueChange = { editOcrText = it },
                                        label = { Text("Texto Completo Lido (OCR)") },
                                        modifier = Modifier.fillMaxWidth(),
                                        maxLines = 5
                                    )

                                    if (parseError != null) {
                                        Text(parseError!!, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.labelMedium)
                                    }
                                }
                            },
                            confirmButton = {
                                TextButton(onClick = {
                                    try {
                                        val parsedDate = sdf.parse(editDateStr) ?: throw Exception("Data inválida")
                                        val parsedAmount = editAmountStr.toDoubleOrNull() ?: 0.0
                                        
                                        viewModel.updateDocumentDetails(
                                            document = doc,
                                            title = editTitle,
                                            category = editCategory,
                                            dateMillis = parsedDate.time,
                                            amount = parsedAmount,
                                            summary = editSummary,
                                            rawOcr = editOcrText
                                        )
                                        showEditDialog = false
                                    } catch (e: Exception) {
                                        parseError = "Erro na data. Por favor, use o formato DD/MM/AAAA."
                                    }
                                }) {
                                    Text("Salvar Alterações")
                                }
                            },
                            dismissButton = {
                                TextButton(onClick = { showEditDialog = false }) {
                                    Text("Cancelar")
                                }
                            }
                        )
                    }

                    if (showDeleteAlert) {
                        AlertDialog(
                            onDismissRequest = { showDeleteAlert = false },
                            title = { Text("Excluir Documento") },
                            text = { Text("Deseja realmente remover permanentemente este arquivo?") },
                            confirmButton = {
                                TextButton(onClick = {
                                    viewModel.deleteDocument(doc)
                                    showDeleteAlert = false
                                    onNavigateBack()
                                }) {
                                    Text("Sim, Excluir", color = MaterialTheme.colorScheme.error)
                                }
                            },
                            dismissButton = {
                                TextButton(onClick = { showDeleteAlert = false }) {
                                    Text("Cancelar")
                                }
                            }
                        )
                    }
                }
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.2f)),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Document Title Header Card
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            val catIcon = getCategoryIcon(doc.category)
                            Icon(
                                imageVector = catIcon,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(24.dp)
                            )
                            Text(
                                text = doc.title,
                                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }

                        val dateStr = SimpleDateFormat("dd 'de' MMMM 'de' yyyy 'às' HH:mm", Locale("pt", "BR")).format(Date(doc.dateMillis))
                        Text(
                            text = "Escaneado em $dateStr",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
                            modifier = Modifier.padding(top = 4.dp, start = 32.dp)
                        )
                        doc.sharedWith?.let { uploader ->
                            Text(
                                text = "Enviado por: $uploader",
                                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.padding(top = 4.dp, start = 32.dp)
                            )
                        }
                    }
                }
            }

            // Supabase Storage Cloud Card (if uploaded)
            if (doc.supabaseStorageUrl != null) {
                item {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.2f)),
                        shape = RoundedCornerShape(16.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.3f))
                    ) {
                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.CloudSync,
                                    contentDescription = null,
                                    tint = Color(0xFF3ECF8E) // Supabase Teal!
                                )
                                Text(
                                    text = "Nuvem Supabase Storage",
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                    color = MaterialTheme.colorScheme.onSecondaryContainer
                                )
                            }
                            
                            Text(
                                text = "Este documento está hospedado com segurança no Supabase Storage.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.8f)
                            )

                            Spacer(modifier = Modifier.height(4.dp))

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedButton(
                                    onClick = {
                                        val clipboard = context.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
                                        val clip = android.content.ClipData.newPlainText("Supabase Storage URL", doc.supabaseStorageUrl)
                                        clipboard.setPrimaryClip(clip)
                                        android.widget.Toast.makeText(context, "Link copiado!", android.widget.Toast.LENGTH_SHORT).show()
                                    },
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Copiar Link")
                                }

                                Button(
                                    onClick = {
                                        try {
                                            val intent = android.content.Intent(android.content.Intent.ACTION_VIEW, Uri.parse(doc.supabaseStorageUrl))
                                            context.startActivity(intent)
                                        } catch (e: Exception) {
                                            android.widget.Toast.makeText(context, "Erro ao abrir link", android.widget.Toast.LENGTH_SHORT).show()
                                        }
                                    },
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(Icons.Default.OpenInBrowser, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Abrir Link")
                                }
                            }
                        }
                    }
                }
            }

            // Google Workspace Sync Actions Control Card
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.3f)),
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.3f))
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.CloudUpload,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = "Sincronização Google Workspace",
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        }
                        
                        Text(
                            text = if (isMockMode) "Modo Simulado Ativo. As ações abaixo simulam interações reais de rede." 
                                   else "Modo Produção Ativo. Envia arquivos reais à sua nuvem vinculada.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f),
                            modifier = Modifier.padding(vertical = 4.dp)
                        )

                        Spacer(modifier = Modifier.height(12.dp))

                        // Actions row
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            // Sync Drive Button
                            Button(
                                onClick = { viewModel.syncToDrive(doc) },
                                modifier = Modifier.fillMaxWidth().testTag("sync_drive_button"),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = if (doc.isSyncedToDrive) Color(0xFF2E7D32) else MaterialTheme.colorScheme.primary
                                )
                            ) {
                                Icon(
                                    imageVector = if (doc.isSyncedToDrive) Icons.Default.Check else Icons.Default.CloudUpload,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = if (doc.isSyncedToDrive) "Sincronizado no Drive!" else "Salvar Texto no Google Drive"
                                )
                            }
                            if (doc.isSyncedToDrive && doc.driveFileId != null) {
                                Text(
                                    text = "Drive File ID: ${doc.driveFileId}",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontFamily = FontFamily.Monospace,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.padding(start = 8.dp)
                                )
                            }

                            // Sync Sheets Button
                            Button(
                                onClick = { viewModel.syncToSheets(doc) },
                                modifier = Modifier.fillMaxWidth().testTag("sync_sheets_button"),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = if (doc.isSyncedToSheets) Color(0xFF1E88E5) else MaterialTheme.colorScheme.secondary
                                )
                            ) {
                                Icon(
                                    imageVector = if (doc.isSyncedToSheets) Icons.Default.Check else Icons.Default.TableChart,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = if (doc.isSyncedToSheets) "Listado na Planilha!" else "Registrar Metadados no Sheets"
                                )
                            }
                            if (doc.isSyncedToSheets && doc.sheetsRowIndex != null) {
                                Text(
                                    text = "Linha da Planilha: #${doc.sheetsRowIndex} (Google Sheets)",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontFamily = FontFamily.Monospace,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.padding(start = 8.dp)
                                )
                            }

                            // Full Sync FAB
                            if (!doc.isSyncedToDrive || !doc.isSyncedToSheets) {
                                OutlinedButton(
                                    onClick = { viewModel.syncToBoth(doc) },
                                    modifier = Modifier.fillMaxWidth().testTag("sync_both_button"),
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Sync,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text("Sincronização Completa de Um Toque")
                                }
                            }
                        }
                    }
                }
            }

            // Document Display Template Rendering (Simulating visual paper)
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = Color(0xFFFCFBF7)), // Warm paper color
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, Color(0xFFE5E2D9))
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        // Drawing document aesthetic header
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.1f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = getCategoryIcon(doc.category),
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                        
                        Text(
                            text = doc.title.uppercase(),
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 2.sp
                            ),
                            color = Color(0xFF423F3B),
                            modifier = Modifier.padding(top = 8.dp, bottom = 12.dp)
                        )

                        Divider(color = Color(0xFFE5E2D9), thickness = 2.dp)

                        Spacer(modifier = Modifier.height(12.dp))

                        // Custom prominent Amount and Date display in the paper simulation
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 4.dp),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "Valor do Gasto",
                                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
                                color = Color(0xFF5C574F)
                            )
                            Text(
                                text = "R$ ${String.format(Locale.US, "%.2f", doc.amount)}",
                                style = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, color = Color(0xFFC62828)),
                            )
                        }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 4.dp),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "Data Documento",
                                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
                                color = Color(0xFF5C574F)
                            )
                            Text(
                                text = SimpleDateFormat("dd/MM/yyyy", Locale.getDefault()).format(Date(doc.dateMillis)),
                                style = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace),
                                color = Color(0xFF2E2D2B)
                            )
                        }

                        Spacer(modifier = Modifier.height(8.dp))
                        Divider(color = Color(0xFFE5E2D9), thickness = 1.dp)
                        Spacer(modifier = Modifier.height(8.dp))

                        // Extracted visual items simulating receipt/invoice lines
                        if (fieldsMap.isNotEmpty()) {
                            fieldsMap.forEach { (key, value) ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 4.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = key,
                                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                        color = Color(0xFF5C574F)
                                    )
                                    Text(
                                        text = value,
                                        style = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace),
                                        color = Color(0xFF2E2D2B)
                                    )
                                }
                            }
                        } else {
                            Text(
                                text = "Nenhum dado estruturado disponível.",
                                style = MaterialTheme.typography.bodySmall,
                                color = Color.Gray
                            )
                        }

                        Spacer(modifier = Modifier.height(16.dp))
                        HorizontalDivider(color = Color(0xFFE5E2D9))
                        Spacer(modifier = Modifier.height(12.dp))

                        Text(
                            text = "ASSINADO DIGITALMENTE POR DOCSAFE",
                            style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 1.sp),
                            color = Color.LightGray,
                            fontFamily = FontFamily.Monospace
                        )
                    }
                }
            }

            // IA Smart Summary Card
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.4f)),
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.tertiary.copy(alpha = 0.2f))
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Info,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.tertiary
                            )
                            Text(
                                text = "Resumo Automático por IA",
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onTertiaryContainer
                            )
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = doc.summary,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onTertiaryContainer
                        )
                    }
                }
            }

            // Raw OCR extracted text Card (Expandable)
            item {
                var isOcrExpanded by remember { mutableStateOf(false) }

                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { isOcrExpanded = !isOcrExpanded },
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.ReceiptLong,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = "Texto Bruto Extraído (OCR)",
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                            Icon(
                                imageVector = if (isOcrExpanded) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                                contentDescription = null
                            )
                        }

                        if (isOcrExpanded) {
                            Spacer(modifier = Modifier.height(12.dp))
                            Divider(color = MaterialTheme.colorScheme.outlineVariant)
                            Spacer(modifier = Modifier.height(12.dp))

                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(max = 250.dp)
                                    .background(
                                        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                                        RoundedCornerShape(8.dp)
                                    )
                                    .verticalScroll(rememberScrollState())
                                    .padding(12.dp)
                            ) {
                                Text(
                                    text = doc.rawOcrText,
                                    style = MaterialTheme.typography.bodySmall,
                                    fontFamily = FontFamily.Monospace,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

// ==========================================
// SCREEN: SCANNER / ADD DOC
// ==========================================

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ScanScreen(
    viewModel: DocSafeViewModel,
    onScanSuccess: (Int) -> Unit,
    onNavigateBack: () -> Unit
) {
    val isScanning by viewModel.isScanning.collectAsStateWithLifecycle()
    val scanError by viewModel.scanError.collectAsStateWithLifecycle()
    val scanSuccessDoc by viewModel.scanSuccessDoc.collectAsStateWithLifecycle()
    
    val context = LocalContext.current
    var selectedTemplateIndex by remember { mutableIntStateOf(0) }
    var selectedTab by remember { mutableIntStateOf(0) }
    var capturedBitmap by remember { mutableStateOf<Bitmap?>(null) }

    // Launcher for taking picture
    val cameraLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicturePreview()
    ) { bitmap: Bitmap? ->
        if (bitmap != null) {
            capturedBitmap = bitmap
        }
    }

    // Launcher for selecting file/image from gallery
    val galleryLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        if (uri != null) {
            val bitmap = try {
                if (Build.VERSION.SDK_INT < 28) {
                    MediaStore.Images.Media.getBitmap(context.contentResolver, uri)
                } else {
                    val source = ImageDecoder.createSource(context.contentResolver, uri)
                    ImageDecoder.decodeBitmap(source) { decoder, _, _ ->
                        decoder.isMutableRequired = true
                    }
                }
            } catch (e: Exception) {
                e.printStackTrace()
                null
            }
            if (bitmap != null) {
                capturedBitmap = bitmap
            }
        }
    }

    LaunchedEffect(scanSuccessDoc) {
        scanSuccessDoc?.let {
            onScanSuccess(it.id)
            viewModel.clearScanState()
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Escaneamento por IA") },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Voltar")
                    }
                }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            if (isScanning) {
                // Beautiful modern light-themed loading scanner interface
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(300.dp)
                        .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.4f), RoundedCornerShape(16.dp))
                        .border(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.3f), RoundedCornerShape(16.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    val infiniteTransition = rememberInfiniteTransition()
                    val scanLineY by infiniteTransition.animateFloat(
                        initialValue = 0f,
                        targetValue = 300f,
                        animationSpec = infiniteRepeatable(
                            animation = tween(1500, easing = LinearEasing),
                            repeatMode = RepeatMode.Reverse
                        )
                    )

                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                        Spacer(modifier = Modifier.height(16.dp))
                        Text(
                            text = "IA analisando documento...",
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.Bold,
                            style = MaterialTheme.typography.titleMedium
                        )
                        Text(
                            text = "Rodando OCR e extração estruturada",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            style = MaterialTheme.typography.bodySmall
                        )
                    }

                    // Elegant scanning laser line
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(3.dp)
                            .offset(y = scanLineY.dp - 150.dp)
                            .background(
                                Brush.horizontalGradient(
                                    colors = listOf(Color.Transparent, MaterialTheme.colorScheme.primary, Color.Transparent)
                                )
                            )
                    )
                }
            } else {
                // Selector: Tabs
                TabRow(selectedTabIndex = selectedTab) {
                    Tab(
                        selected = selectedTab == 0,
                        onClick = { selectedTab = 0 },
                        text = { Text("Scan por IA", style = MaterialTheme.typography.labelMedium) }
                    )
                    Tab(
                        selected = selectedTab == 1,
                        onClick = { selectedTab = 1 },
                        text = { Text("Upload Supabase", style = MaterialTheme.typography.labelMedium) }
                    )
                    Tab(
                        selected = selectedTab == 2,
                        onClick = { selectedTab = 2 },
                        text = { Text("Modelos de Teste", style = MaterialTheme.typography.labelMedium) }
                    )
                }

                if (selectedTab == 2) {
                    // Templates Selector Screen
                    Text(
                        text = "Selecione um documento modelo para testar:",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        modifier = Modifier.fillMaxWidth()
                    )

                    // Horizontal template options
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        items(viewModel.mockTemplates.size) { idx ->
                            val template = viewModel.mockTemplates[idx]
                            val isSelected = selectedTemplateIndex == idx
                            
                            Card(
                                modifier = Modifier
                                    .width(160.dp)
                                    .clickable { selectedTemplateIndex = idx }
                                    .testTag("template_card_$idx"),
                                colors = CardDefaults.cardColors(
                                    containerColor = if (isSelected) MaterialTheme.colorScheme.primaryContainer 
                                                    else MaterialTheme.colorScheme.surface
                                ),
                                border = BorderStroke(
                                    width = if (isSelected) 2.dp else 1.dp,
                                    color = if (isSelected) MaterialTheme.colorScheme.primary 
                                            else MaterialTheme.colorScheme.outlineVariant
                                )
                            ) {
                                Column(
                                    modifier = Modifier.padding(12.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Icon(
                                        imageVector = getCategoryIcon(template.category),
                                        contentDescription = null,
                                        tint = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(36.dp)
                                    )
                                    Spacer(modifier = Modifier.height(8.dp))
                                    Text(
                                        text = template.title,
                                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                        textAlign = TextAlign.Center,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = when(template.category) {
                                            "Receipt" -> "Recibo"
                                            "Invoice" -> "Fatura"
                                            "Contract" -> "Contrato"
                                            else -> "Documento"
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f)
                                    )
                                }
                            }
                        }
                    }

                    // Template details card
                    val selectedTemplate = viewModel.mockTemplates[selectedTemplateIndex]
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f)),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Text(
                                text = "Pré-visualização dos Metadados do Modelo:",
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(text = "Título: ${selectedTemplate.title}", fontWeight = FontWeight.Bold)
                            Text(text = "Categoria: ${selectedTemplate.category}")
                            Text(text = "Resumo Esperado: ${selectedTemplate.summary}")
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = "Texto de OCR Simulado:\n${selectedTemplate.ocrText}",
                                style = MaterialTheme.typography.bodySmall,
                                fontFamily = FontFamily.Monospace,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 4,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier
                                    .background(MaterialTheme.colorScheme.surface, RoundedCornerShape(4.dp))
                                    .padding(8.dp)
                                    .fillMaxWidth()
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    Button(
                        onClick = {
                            viewModel.processDocument(selectedTemplate)
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(56.dp)
                            .testTag("analyze_template_button"),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(Icons.Default.CloudUpload, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Iniciar Análise de Documento", fontWeight = FontWeight.Bold, fontSize = 16.sp)
                    }

                } else if (selectedTab == 1) {
                    SupabaseStorageUploadView(viewModel = viewModel)
                } else {
                    // Real Camera & Image Picker Flow
                    Text(
                        text = "Enviar Arquivo ou Tirar Foto com IA",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        modifier = Modifier.fillMaxWidth()
                    )

                    // Virtual camera / File preview viewfinder (Modern Light Aesthetic)
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(280.dp)
                            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f), RoundedCornerShape(16.dp))
                            .border(2.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.4f), RoundedCornerShape(16.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        if (capturedBitmap != null) {
                            // Display selected file or captured photo preview!
                            Box(modifier = Modifier.fillMaxSize()) {
                                androidx.compose.foundation.Image(
                                    bitmap = capturedBitmap!!.asImageBitmap(),
                                    contentDescription = "Pré-visualização do documento",
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .padding(4.dp)
                                        .clip(RoundedCornerShape(12.dp)),
                                    contentScale = ContentScale.Fit
                                )

                                // Remove image button
                                FilledTonalIconButton(
                                    onClick = { capturedBitmap = null },
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .padding(12.dp)
                                        .size(36.dp),
                                    colors = IconButtonDefaults.filledTonalIconButtonColors(
                                        containerColor = MaterialTheme.colorScheme.errorContainer,
                                        contentColor = MaterialTheme.colorScheme.onErrorContainer
                                    )
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Close, 
                                        contentDescription = "Limpar imagem",
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        } else {
                            // Viewfinder instructions when no image is loaded
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier.padding(24.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.CloudUpload,
                                    contentDescription = null,
                                    modifier = Modifier.size(64.dp),
                                    tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.8f)
                                )
                                Spacer(modifier = Modifier.height(12.dp))
                                Text(
                                    text = "Selecione ou capture uma imagem",
                                    color = MaterialTheme.colorScheme.onSurface,
                                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
                                    textAlign = TextAlign.Center
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = "A IA analisará o texto (OCR), o título, o valor total e categorizará seu documento automaticamente.",
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    style = MaterialTheme.typography.bodySmall,
                                    textAlign = TextAlign.Center
                                )
                            }
                        }

                        // Framing corners (using brand colors for modern, elegant look)
                        Box(modifier = Modifier.align(Alignment.TopStart).padding(12.dp).size(20.dp).border(3.dp, MaterialTheme.colorScheme.primary, RoundedCornerShape(topStart = 8.dp)))
                        Box(modifier = Modifier.align(Alignment.TopEnd).padding(12.dp).size(20.dp).border(3.dp, MaterialTheme.colorScheme.primary, RoundedCornerShape(topEnd = 8.dp)))
                        Box(modifier = Modifier.align(Alignment.BottomStart).padding(12.dp).size(20.dp).border(3.dp, MaterialTheme.colorScheme.primary, RoundedCornerShape(bottomStart = 8.dp)))
                        Box(modifier = Modifier.align(Alignment.BottomEnd).padding(12.dp).size(20.dp).border(3.dp, MaterialTheme.colorScheme.primary, RoundedCornerShape(bottomEnd = 8.dp)))
                    }

                    if (capturedBitmap == null) {
                        // Let user pick or capture an image
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Button(
                                onClick = { cameraLauncher.launch() },
                                modifier = Modifier
                                    .weight(1f)
                                    .height(52.dp)
                                    .testTag("take_photo_button"),
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.secondary)
                            ) {
                                Icon(Icons.Default.PhotoCamera, contentDescription = null)
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Tirar Foto", fontWeight = FontWeight.Bold)
                            }

                            Button(
                                onClick = { galleryLauncher.launch("image/*") },
                                modifier = Modifier
                                    .weight(1f)
                                    .height(52.dp)
                                    .testTag("upload_file_button"),
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.tertiary)
                            ) {
                                Icon(Icons.Default.Image, contentDescription = null)
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Enviar Arquivo", fontWeight = FontWeight.Bold)
                            }
                        }
                    } else {
                        // Image is ready, trigger AI analysis!
                        Button(
                            onClick = {
                                viewModel.processDocument(null, capturedBitmap)
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(56.dp)
                                .testTag("analyze_custom_image_button"),
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)
                        ) {
                            Icon(Icons.Default.CloudUpload, contentDescription = null)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Processar Documento com IA", fontWeight = FontWeight.Bold, fontSize = 16.sp)
                        }
                        
                        OutlinedButton(
                            onClick = { capturedBitmap = null },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(Icons.Default.Refresh, contentDescription = null)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Limpar e Escolher Outro", fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }

            if (scanError != null) {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(16.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.Warning,
                            contentDescription = "Erro",
                            tint = MaterialTheme.colorScheme.error
                        )
                        Text(
                            text = scanError ?: "",
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                }
            }
        }
    }
}

// ==========================================
// SCREEN: GOOGLE WORKSPACE SETTINGS & CONSOLE
// ==========================================

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    viewModel: DocSafeViewModel,
    onNavigateBack: () -> Unit
) {
    var tokenInput by remember { mutableStateOf(viewModel.oauthToken) }
    var folderInput by remember { mutableStateOf(viewModel.driveFolderName) }
    var sheetIdInput by remember { mutableStateOf(viewModel.sheetsSpreadsheetId) }
    var isMockEnabled by remember { mutableStateOf(viewModel.useMockMode) }

    val logs by viewModel.apiLogs.collectAsStateWithLifecycle()

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Configurações & Console") },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Voltar")
                    }
                },
                actions = {
                    TextButton(
                        onClick = {
                            viewModel.updateConfig(
                                token = tokenInput,
                                folder = folderInput,
                                sheetId = sheetIdInput,
                                mock = isMockEnabled
                            )
                            onNavigateBack()
                        },
                        modifier = Modifier.testTag("save_config_button")
                    ) {
                        Text("Salvar", fontWeight = FontWeight.Bold)
                    }
                }
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.2f)),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Integration Config Card
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text(
                            text = "Acesso Google Workspace",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                        )

                        Divider(color = MaterialTheme.colorScheme.outlineVariant)

                        // Mode selector
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text("Modo Simulação Inteligente", fontWeight = FontWeight.Bold)
                                Text(
                                    "Simula requisições sem tokens reais",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Switch(
                                checked = isMockEnabled,
                                onCheckedChange = { isMockEnabled = it },
                                modifier = Modifier.testTag("mock_mode_switch")
                            )
                        }

                        Spacer(modifier = Modifier.height(4.dp))

                        // Access Token (Visible if Mock is Disabled or for advanced setup)
                        Text(
                            text = "Token de Acesso OAuth2",
                            fontWeight = FontWeight.Bold,
                            style = MaterialTheme.typography.bodyMedium
                        )
                        OutlinedTextField(
                            value = tokenInput,
                            onValueChange = { tokenInput = it },
                            placeholder = { Text("ya29.a0Acv...") },
                            modifier = Modifier.fillMaxWidth().testTag("token_input_field"),
                            singleLine = true,
                            shape = RoundedCornerShape(8.dp),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                            visualTransformation = PasswordVisualTransformation()
                        )
                        Text(
                            text = "Dica: Cole um Access Token do OAuth Playground do Google para interações reais de nuvem.",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        // Folder name Config
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "Nome da Pasta no Google Drive",
                            fontWeight = FontWeight.Bold,
                            style = MaterialTheme.typography.bodyMedium
                        )
                        OutlinedTextField(
                            value = folderInput,
                            onValueChange = { folderInput = it },
                            modifier = Modifier.fillMaxWidth().testTag("folder_input_field"),
                            singleLine = true,
                            shape = RoundedCornerShape(8.dp)
                        )

                        // Sheet ID config
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "ID da Planilha Google Sheets",
                            fontWeight = FontWeight.Bold,
                            style = MaterialTheme.typography.bodyMedium
                        )
                        OutlinedTextField(
                            value = sheetIdInput,
                            onValueChange = { sheetIdInput = it },
                            modifier = Modifier.fillMaxWidth().testTag("sheet_id_input_field"),
                            singleLine = true,
                            shape = RoundedCornerShape(8.dp)
                        )
                    }
                }
            }

            // Real-time API Traffic Console Log Terminal (Modern Light Aesthetic)
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Terminal,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary
                                )
                                Text(
                                    text = "Console de Tráfego HTTP",
                                    style = MaterialTheme.typography.titleMedium.copy(
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                )
                            }
                            
                            TextButton(onClick = { viewModel.addLog("SYSTEM", "CLEAR", "Console logs cleared.") }) {
                                Text("Limpar", color = MaterialTheme.colorScheme.primary)
                            }
                        }

                        Text(
                            text = "Exibe as requisições REST feitas para as APIs do Drive, Sheets e Gemini.",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(bottom = 12.dp)
                        )

                        Divider(color = MaterialTheme.colorScheme.outlineVariant)

                        Spacer(modifier = Modifier.height(12.dp))

                        // Logs Container with beautiful light slate theme background
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(260.dp)
                                .verticalScroll(rememberScrollState())
                                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f), RoundedCornerShape(8.dp))
                                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(8.dp))
                                .padding(8.dp)
                        ) {
                            if (logs.isEmpty()) {
                                Text(
                                    text = "> Sem logs de tráfego de API ainda.\n> Execute escaneamentos ou sincronizações para ver requisições.",
                                    fontFamily = FontFamily.Monospace,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
                                    style = MaterialTheme.typography.bodySmall
                                )
                            } else {
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    logs.forEach { log ->
                                        Column(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.6f), RoundedCornerShape(4.dp))
                                                .padding(6.dp)
                                        ) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween
                                            ) {
                                                Text(
                                                    text = "[${log.timestamp}]",
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                                                    style = MaterialTheme.typography.labelSmall,
                                                    fontFamily = FontFamily.Monospace
                                                )
                                                Text(
                                                    text = log.status,
                                                    color = when(log.status) {
                                                        "SUCCESS" -> Color(0xFF2E7D32)
                                                        "PENDING" -> Color(0xFFE65100)
                                                        else -> Color(0xFFC62828)
                                                    },
                                                    style = MaterialTheme.typography.labelSmall,
                                                    fontFamily = FontFamily.Monospace,
                                                    fontWeight = FontWeight.Bold
                                                )
                                            }
                                            
                                            Text(
                                                text = "${log.method} ${log.url}",
                                                color = Color(0xFF1565C0), // Darker professional blue
                                                style = MaterialTheme.typography.bodySmall,
                                                fontFamily = FontFamily.Monospace,
                                                fontWeight = FontWeight.Bold
                                            )
                                            
                                            log.requestSnippet?.let {
                                                Text(
                                                    text = "REQ: $it",
                                                    color = Color(0xFFE65100), // Darker orange
                                                    style = MaterialTheme.typography.labelSmall,
                                                    fontFamily = FontFamily.Monospace,
                                                    maxLines = 3,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }

                                            log.responseSnippet?.let {
                                                Text(
                                                    text = "RES: $it",
                                                    color = Color(0xFF37474F), // Slate gray
                                                    style = MaterialTheme.typography.labelSmall,
                                                    fontFamily = FontFamily.Monospace,
                                                    maxLines = 5,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                        }
                                        Divider(color = MaterialTheme.colorScheme.outlineVariant, thickness = 1.dp)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

// ==========================================
// HELPER METHODS
// ==========================================

fun getCategoryIcon(category: String): ImageVector {
    return when (category.lowercase()) {
        "receipt" -> Icons.Default.ReceiptLong
        "invoice" -> Icons.Default.Description
        "contract" -> Icons.Default.Article
        "identity" -> Icons.Default.Badge
        else -> Icons.Default.CloudQueue
    }
}

fun getCategoryColors(category: String): Pair<Color, Color> {
    return when (category.lowercase()) {
        "receipt" -> Pair(Color(0xFFE8F5E9), Color(0xFF2E7D32)) // Green
        "invoice" -> Pair(Color(0xFFE3F2FD), Color(0xFF1565C0)) // Blue
        "contract" -> Pair(Color(0xFFFFF3E0), Color(0xFFE65100)) // Orange
        "identity" -> Pair(Color(0xFFEDE7F6), Color(0xFF5E35B1)) // Purple
        else -> Pair(Color(0xFFF5F5F5), Color(0xFF424242)) // Gray
    }
}

// ==========================================
// ADDITIONAL SCREENS FOR LIGHT INTUITIVE SYSTEM
// ==========================================

data class ChartBar(val label: String, val value: Double, val fullLabel: String)

@Composable
fun AtrativoButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    gradient: Brush = Brush.horizontalGradient(listOf(Color(0xFF6366F1), Color(0xFF4F46E5))),
    testTag: String = ""
) {
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .height(52.dp)
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .testTag(testTag),
        color = Color.Transparent,
        shadowElevation = 4.dp
    ) {
        Box(
            modifier = Modifier
                .background(gradient)
                .fillMaxSize(),
            contentAlignment = Alignment.Center
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
                modifier = Modifier.padding(horizontal = 16.dp)
            ) {
                if (icon != null) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                }
                Text(
                    text = text,
                    style = MaterialTheme.typography.bodyLarge.copy(
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    )
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LoginScreen(
    viewModel: DocSafeViewModel,
    onLoginSuccess: () -> Unit
) {
    var isSignUpMode by remember { mutableStateOf(false) }
    
    // Form fields
    var name by remember { mutableStateOf("") }
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var confirmPassword by remember { mutableStateOf("") }
    
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var successMessage by remember { mutableStateOf<String?>(null) }
    var selectedRole by remember { mutableStateOf("ADMIN") }
    
    val registeredUsers = remember { mutableStateListOf<LocalUser>() }
    
    // Load registered users from SharedPreferences via ViewModel
    LaunchedEffect(isSignUpMode) {
        registeredUsers.clear()
        registeredUsers.addAll(viewModel.getRegisteredUsers())
    }
    
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.25f),
                        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.15f),
                        MaterialTheme.colorScheme.background
                    )
                )
            ),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(24.dp)
                .verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Beautiful AegisDocs AI Custom Vector Logo
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier.size(110.dp)
            ) {
                // Outer glowing circle
                Box(
                    modifier = Modifier
                        .size(110.dp)
                        .clip(CircleShape)
                        .background(
                            Brush.radialGradient(
                                colors = listOf(
                                    MaterialTheme.colorScheme.primary.copy(alpha = 0.25f),
                                    Color.Transparent
                                )
                            )
                        )
                )

                // Outer decorative sweep ring
                Box(
                    modifier = Modifier
                        .size(92.dp)
                        .border(
                            width = 2.dp,
                            brush = Brush.sweepGradient(
                                colors = listOf(
                                    MaterialTheme.colorScheme.primary,
                                    MaterialTheme.colorScheme.tertiary,
                                    MaterialTheme.colorScheme.secondary,
                                    MaterialTheme.colorScheme.primary
                                )
                            ),
                            shape = CircleShape
                        )
                )

                // Middle container with gradient
                Box(
                    modifier = Modifier
                        .size(76.dp)
                        .clip(RoundedCornerShape(22.dp))
                        .background(
                            Brush.linearGradient(
                                colors = listOf(
                                    MaterialTheme.colorScheme.primary,
                                    MaterialTheme.colorScheme.tertiary
                                )
                            )
                        )
                        .padding(2.dp),
                    contentAlignment = Alignment.Center
                ) {
                    // Inner dark container for high-tech contrast
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .clip(RoundedCornerShape(20.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.9f)),
                        contentAlignment = Alignment.Center
                    ) {
                        // Nested folder/lock/star icons
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Folder,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(42.dp)
                            )
                            Icon(
                                imageVector = Icons.Default.Lock,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier
                                    .size(18.dp)
                                    .align(Alignment.BottomCenter)
                                    .padding(bottom = 2.dp)
                            )
                            Icon(
                                imageVector = Icons.Default.Star,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.tertiary,
                                modifier = Modifier
                                    .size(14.dp)
                                    .align(Alignment.TopEnd)
                            )
                        }
                    }
                }
            }

            Text(
                text = "AegisDocs AI",
                style = MaterialTheme.typography.headlineLarge.copy(
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = (-0.5).sp
                ),
                color = MaterialTheme.colorScheme.primary
            )
            
            Text(
                text = "Seu cofre inteligente & OCR ultra-seguro",
                style = MaterialTheme.typography.bodyMedium,
                textAlign = TextAlign.Center,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            // Form Card
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                shape = RoundedCornerShape(28.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)),
                elevation = CardDefaults.cardElevation(defaultElevation = 6.dp)
            ) {
                Column(
                    modifier = Modifier.padding(24.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    // Mode Selector (Beautiful pills/tab selector)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(
                                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                                RoundedCornerShape(12.dp)
                            )
                            .padding(4.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(40.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(
                                    if (!isSignUpMode) MaterialTheme.colorScheme.primary 
                                    else Color.Transparent
                                )
                                .clickable { 
                                    isSignUpMode = false 
                                    errorMessage = null
                                    successMessage = null
                                }
                                .testTag("tab_login"),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "Entrar",
                                fontWeight = FontWeight.Bold,
                                color = if (!isSignUpMode) Color.White else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(40.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(
                                    if (isSignUpMode) MaterialTheme.colorScheme.primary 
                                    else Color.Transparent
                                )
                                .clickable { 
                                    isSignUpMode = true 
                                    errorMessage = null
                                    successMessage = null
                                }
                                .testTag("tab_signup"),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "Cadastrar",
                                fontWeight = FontWeight.Bold,
                                color = if (isSignUpMode) Color.White else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Text(
                        text = if (isSignUpMode) "Criar Nova Conta" else "Acessar Conta",
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface
                    )

                    // Informational guidance cards to eliminate any confusion
                    if (isSignUpMode) {
                        Card(
                            colors = CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.25f)
                            ),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth(),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.2f))
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Text(
                                    text = "⭐ Cadastro como Administrador",
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = "Selecione \"Administrador\" no final do formulário para criar sua própria rede privada e gerenciar usuários vinculados. Seus colaboradores devem se cadastrar como \"Usuário Comum\".",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    } else {
                        Card(
                            colors = CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.25f)
                            ),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth(),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.2f))
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Text(
                                    text = "🔑 Acesso como Administrador",
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                    color = MaterialTheme.colorScheme.secondary
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = "Caso já tenha se cadastrado como Administrador anteriormente, basta entrar com seu e-mail e senha. O sistema reconhecerá automaticamente seu acesso de administrador.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }

                    // Error & Success Feedback banners
                    if (errorMessage != null) {
                        Card(
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Default.Info, null, tint = MaterialTheme.colorScheme.error)
                                Text(
                                    text = errorMessage!!,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onErrorContainer
                                )
                            }
                        }
                    }

                    if (successMessage != null) {
                        Card(
                            colors = CardDefaults.cardColors(containerColor = Color(0xFFE8F5E9)),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Default.Check, null, tint = Color(0xFF2E7D32))
                                Text(
                                    text = successMessage!!,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Color(0xFF1B5E20)
                                )
                            }
                        }
                    }

                    if (isSignUpMode) {
                        // SIGN UP FORM
                        OutlinedTextField(
                            value = name,
                            onValueChange = { name = it },
                            label = { Text("Nome Completo") },
                            placeholder = { Text("Seu nome ou apelido") },
                            modifier = Modifier.fillMaxWidth(),
                            leadingIcon = { Icon(Icons.Default.Person, null) },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp)
                        )

                        OutlinedTextField(
                            value = email,
                            onValueChange = { email = it },
                            label = { Text("E-mail ou Gmail") },
                            placeholder = { Text("Ex: seu_nome@gmail.com") },
                            modifier = Modifier.fillMaxWidth(),
                            leadingIcon = { Icon(Icons.Default.Email, null) },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp)
                        )

                        OutlinedTextField(
                            value = password,
                            onValueChange = { password = it },
                            label = { Text("Senha") },
                            visualTransformation = PasswordVisualTransformation(),
                            modifier = Modifier.fillMaxWidth(),
                            leadingIcon = { Icon(Icons.Default.Lock, null) },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp)
                        )

                        OutlinedTextField(
                            value = confirmPassword,
                            onValueChange = { confirmPassword = it },
                            label = { Text("Confirmar Senha") },
                            visualTransformation = PasswordVisualTransformation(),
                            modifier = Modifier.fillMaxWidth(),
                            leadingIcon = { Icon(Icons.Default.Lock, null) },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp)
                        )

                        Spacer(modifier = Modifier.height(8.dp))

                        Text(
                            text = "Selecione o Tipo de Perfil:",
                            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold),
                            modifier = Modifier.align(Alignment.Start),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Card(
                                modifier = Modifier
                                    .weight(1f)
                                    .clickable { selectedRole = "GUEST" }
                                    .testTag("role_guest_card"),
                                colors = CardDefaults.cardColors(
                                    containerColor = if (selectedRole == "GUEST") MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface
                                ),
                                border = BorderStroke(
                                    width = if (selectedRole == "GUEST") 2.dp else 1.dp,
                                    color = if (selectedRole == "GUEST") MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
                                ),
                                shape = RoundedCornerShape(16.dp)
                            ) {
                                Column(
                                    modifier = Modifier.padding(10.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Person,
                                        contentDescription = null,
                                        tint = if (selectedRole == "GUEST") MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(24.dp)
                                    )
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(
                                        text = "Usuário Comum",
                                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                        color = if (selectedRole == "GUEST") MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface
                                    )
                                    Spacer(modifier = Modifier.height(2.dp))
                                    Text(
                                        text = "Sincroniza dados com o ADM via código",
                                        style = MaterialTheme.typography.bodySmall,
                                        fontSize = 9.sp,
                                        lineHeight = 11.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        textAlign = androidx.compose.ui.text.style.TextAlign.Center
                                    )
                                }
                            }

                            Card(
                                modifier = Modifier
                                    .weight(1f)
                                    .clickable { selectedRole = "ADMIN" }
                                    .testTag("role_admin_card"),
                                colors = CardDefaults.cardColors(
                                    containerColor = if (selectedRole == "ADMIN") MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface
                                ),
                                border = BorderStroke(
                                    width = if (selectedRole == "ADMIN") 2.dp else 1.dp,
                                    color = if (selectedRole == "ADMIN") MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
                                ),
                                shape = RoundedCornerShape(16.dp)
                            ) {
                                Column(
                                    modifier = Modifier.padding(10.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Star,
                                        contentDescription = null,
                                        tint = if (selectedRole == "ADMIN") MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(24.dp)
                                    )
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(
                                        text = "Administrador",
                                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                        color = if (selectedRole == "ADMIN") MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface
                                    )
                                    Spacer(modifier = Modifier.height(2.dp))
                                    Text(
                                        text = "Gerencia sua própria rede de usuários",
                                        style = MaterialTheme.typography.bodySmall,
                                        fontSize = 9.sp,
                                        lineHeight = 11.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        textAlign = androidx.compose.ui.text.style.TextAlign.Center
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(10.dp))

                        Spacer(modifier = Modifier.height(8.dp))

                        // Visually attractive Sign Up button with a brilliant blue-to-violet gradient
                        AtrativoButton(
                            text = "Cadastrar e Entrar 🚀",
                            onClick = {
                                if (name.isBlank() || email.isBlank() || password.isBlank()) {
                                    errorMessage = "Preencha todos os campos obrigatórios."
                                    return@AtrativoButton
                                }
                                if (!email.contains("@")) {
                                    errorMessage = "Por favor, insira um e-mail válido."
                                    return@AtrativoButton
                                }
                                if (password != confirmPassword) {
                                    errorMessage = "As senhas não coincidem."
                                    return@AtrativoButton
                                }
                                
                                val role = selectedRole
                                val newUser = LocalUser(email, name, password, role)
                                
                                if (viewModel.registerUser(newUser)) {
                                    successMessage = "Conta criada com sucesso!"
                                    errorMessage = null
                                    viewModel.loginWithCredentials(email, password)
                                    onLoginSuccess()
                                } else {
                                    errorMessage = "Este e-mail já está cadastrado."
                                }
                            },
                            gradient = Brush.horizontalGradient(listOf(Color(0xFF2563EB), Color(0xFF7C3AED))),
                            testTag = "submit_signup_button"
                        )
                    } else {
                        // LOGIN FORM
                        OutlinedTextField(
                            value = email,
                            onValueChange = { email = it },
                            label = { Text("E-mail Google ou Cadastrado") },
                            placeholder = { Text("Ex: admin@gmail.com") },
                            modifier = Modifier.fillMaxWidth(),
                            leadingIcon = { Icon(Icons.Default.Email, null) },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp)
                        )

                        OutlinedTextField(
                            value = password,
                            onValueChange = { password = it },
                            label = { Text("Senha") },
                            visualTransformation = PasswordVisualTransformation(),
                            modifier = Modifier.fillMaxWidth(),
                            leadingIcon = { Icon(Icons.Default.Lock, null) },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp)
                        )

                        Spacer(modifier = Modifier.height(8.dp))

                        // Visually attractive Login button with brilliant violet-to-pink gradient
                        AtrativoButton(
                            text = "Acessar Minha Conta ✨",
                            onClick = {
                                if (email.isBlank() || password.isBlank()) {
                                    errorMessage = "Preencha o e-mail e a senha."
                                    return@AtrativoButton
                                }
                                val success = viewModel.loginWithCredentials(email, password)
                                if (success) {
                                    onLoginSuccess()
                                } else {
                                    errorMessage = "E-mail ou senha incorretos."
                                }
                            },
                            gradient = Brush.horizontalGradient(listOf(Color(0xFF7C3AED), Color(0xFFDB2777))),
                            testTag = "submit_login_button"
                        )
                    }
                }
            }

            // Interactive "Click to login" Quick Accounts Section (Satisfies "Faz o cadastro depois só clicar em entrar na conta que cadastrou")
            if (registeredUsers.isNotEmpty()) {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)),
                    shape = RoundedCornerShape(20.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f))
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Default.AccountCircle, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                            Text(
                                text = "Entrar com um Clique",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        
                        Text(
                            text = "Contas memorizadas neste dispositivo. Toque para acessar instantaneamente:",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f)
                        )

                        // List of clickable users
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            registeredUsers.forEach { user ->
                                Card(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            viewModel.loginWithCredentials(user.email, user.password)
                                            onLoginSuccess()
                                        },
                                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                    shape = RoundedCornerShape(12.dp),
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                                ) {
                                    Row(
                                        modifier = Modifier.padding(12.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(36.dp)
                                                .clip(CircleShape)
                                                .background(
                                                    if (user.role == "ADMIN") MaterialTheme.colorScheme.primary 
                                                    else MaterialTheme.colorScheme.secondary
                                                ),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(
                                                text = user.name.take(1).uppercase(),
                                                color = Color.White,
                                                fontWeight = FontWeight.Bold
                                            )
                                        }
                                        
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = user.name,
                                                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
                                                color = MaterialTheme.colorScheme.onSurface
                                            )
                                            Text(
                                                text = if (user.email.lowercase() == "thiago.cloud.t1986@gmail.com") "adm.supremo@aegisdocs.com" else user.email,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }

                                        SuggestionChip(
                                            onClick = {},
                                            label = { 
                                                Text(
                                                    text = if (user.role == "ADMIN") "Admin" else "Individual",
                                                    style = MaterialTheme.typography.bodySmall
                                                ) 
                                            }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            Text(
                text = "Tudo que os usuários comuns salvarem é visualizado e gerenciado pelo Administrador. Ambas as contas compartilham as métricas unificadas em tempo real nos gráficos do painel principal.",
                style = MaterialTheme.typography.bodySmall,
                textAlign = TextAlign.Center,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f)
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MenuScreen(
    viewModel: DocSafeViewModel,
    onNavigateToScan: () -> Unit,
    onNavigateToDb: () -> Unit,
    onNavigateToSettings: () -> Unit,
    onLogout: () -> Unit
) {
    val documents by viewModel.documents.collectAsStateWithLifecycle()
    val userEmail by viewModel.userEmail.collectAsStateWithLifecycle()
    val userRole by viewModel.userRole.collectAsStateWithLifecycle()
    val userName by viewModel.userName.collectAsStateWithLifecycle()
    val registeredUsers by viewModel.registeredUsers.collectAsStateWithLifecycle()

    val cal = remember { Calendar.getInstance() }
    val formatMonthFull = remember { SimpleDateFormat("MMMM 'de' yyyy", Locale("pt", "BR")) }
    
    val monthlyData = remember(documents) {
        val formatMonth = SimpleDateFormat("MMM", Locale("pt", "BR"))
        val groupMap = mutableMapOf<String, Double>()
        val keyToLabelMap = mutableMapOf<String, String>()
        val keyToMonthFullMap = mutableMapOf<String, String>()
        
        documents.forEach { doc ->
            if (doc.amount > 0) {
                cal.timeInMillis = doc.dateMillis
                val yr = cal.get(Calendar.YEAR)
                val mth = cal.get(Calendar.MONTH)
                val key = String.format(Locale.US, "%04d-%02d", yr, mth + 1)
                groupMap[key] = (groupMap[key] ?: 0.0) + doc.amount
                keyToLabelMap[key] = formatMonth.format(cal.time).uppercase()
                keyToMonthFullMap[key] = formatMonthFull.format(cal.time)
            }
        }
        
        val sortedKeys = groupMap.keys.sorted()
        val maxSpendMonthKey = groupMap.maxByOrNull { it.value }?.key
        val maxSpendYearKey = documents.filter { it.amount > 0 }
            .groupBy { 
                cal.timeInMillis = it.dateMillis
                cal.get(Calendar.YEAR).toString()
            }
            .mapValues { entry -> entry.value.sumOf { it.amount } }
            .maxByOrNull { it.value }?.key
            
        val chartBars = sortedKeys.takeLast(5).map { k ->
            ChartBar(
                label = keyToLabelMap[k] ?: "",
                value = groupMap[k] ?: 0.0,
                fullLabel = keyToMonthFullMap[k] ?: ""
            )
        }
        
        val highestMonthText = maxSpendMonthKey?.let { key ->
            val parts = key.split("-")
            val year = parts.getOrNull(0) ?: ""
            val monthNum = parts.getOrNull(1)?.toIntOrNull() ?: 1
            val monthAbbrev = SimpleDateFormat("MMMM", Locale("pt", "BR")).format(Calendar.getInstance().apply { set(Calendar.MONTH, monthNum - 1) }.time).replaceFirstChar { it.uppercase() }
            "$monthAbbrev/$year\nR$ ${String.format(Locale("pt", "BR"), "%.2f", groupMap[key])}"
        } ?: "Nenhum"

        val highestYearText = maxSpendYearKey?.let { yr ->
            val yrTotal = documents.filter { 
                cal.timeInMillis = it.dateMillis
                cal.get(Calendar.YEAR).toString() == yr
            }.sumOf { it.amount }
            "Ano $yr\nR$ ${String.format(Locale("pt", "BR"), "%.2f", yrTotal)}"
        } ?: "Nenhum"

        Triple(chartBars, highestMonthText, highestYearText)
    }

    val chartBars = monthlyData.first
    val highestMonth = monthlyData.second
    val highestYear = monthlyData.third

    // Calculate dynamic categories sorted by frequency of occurrence (items that appear the most)
    val categoryAnalytics = remember(documents) {
        val totalAmountAll = documents.sumOf { it.amount }
        val grouped = documents.groupBy { it.category.ifBlank { "Outros" } }
        grouped.map { (cat, docs) ->
            val catTotal = docs.sumOf { it.amount }
            val percentage = if (totalAmountAll > 0) (catTotal / totalAmountAll).toFloat() else 0f
            Triple(cat, catTotal, percentage to docs.size)
        }.sortedByDescending { it.third.second } // Sort by count (frequency of appearance)
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("AegisDocs AI") },
                actions = {
                    IconButton(onClick = onLogout) {
                        Icon(
                            imageVector = Icons.Default.ExitToApp,
                            contentDescription = "Sair",
                            tint = MaterialTheme.colorScheme.error
                        )
                    }
                }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Welcoming User Banner
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.4f)),
                shape = RoundedCornerShape(16.dp)
            ) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primary),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = userName.take(1).uppercase(),
                            color = Color.White,
                            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold)
                        )
                    }
                    Column {
                        Text(
                            text = "Olá, $userName 👋",
                            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold)
                        )
                        Text(
                            text = if (userEmail.lowercase() == "thiago.cloud.t1986@gmail.com") "adm.supremo@aegisdocs.com" else userEmail,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            SuggestionChip(
                                onClick = {},
                                label = { Text(if (userRole == "ADMIN") "Administrador" else "Usuário Comum") },
                                colors = SuggestionChipDefaults.suggestionChipColors(
                                    labelColor = if (userRole == "ADMIN") MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.secondary
                                )
                            )
                        }
                    }
                }
            }

            // GUEST OR ADMIN INTEGRATION & CODE SYNC PANEL
            if (userRole == "GUEST") {
                val currentUserDetails = remember(registeredUsers, userEmail) {
                    registeredUsers.find { it.email.lowercase() == userEmail.lowercase() }
                }
                
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(
                        containerColor = if (currentUserDetails?.isApproved == true) {
                            Color(0xFFE8F5E9) // Light green
                        } else {
                            Color(0xFFFFF3E0) // Light orange
                        }
                    ),
                    shape = RoundedCornerShape(20.dp),
                    border = BorderStroke(
                        1.dp,
                        if (currentUserDetails?.isApproved == true) Color(0xFFA5D6A7) else Color(0xFFFFCC80)
                    )
                ) {
                    Column(modifier = Modifier.padding(18.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = if (currentUserDetails?.isApproved == true) Icons.Default.CheckCircle else Icons.Default.Info,
                                contentDescription = null,
                                tint = if (currentUserDetails?.isApproved == true) Color(0xFF2E7D32) else Color(0xFFE65100),
                                modifier = Modifier.size(26.dp)
                            )
                            Text(
                                text = if (currentUserDetails?.isApproved == true) "Sincronização Ativa ✅" else "Sincronização Pendente ⏳",
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                color = if (currentUserDetails?.isApproved == true) Color(0xFF1B5E20) else Color(0xFFE65100)
                            )
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = if (currentUserDetails?.isApproved == true) {
                                val adminEmailDisplay = if (currentUserDetails?.linkedAdminEmail?.lowercase() == "thiago.cloud.t1986@gmail.com") "adm.supremo@aegisdocs.com" else (currentUserDetails?.linkedAdminEmail ?: "")
                                "Parabéns! Sua conta foi unificada ao cofre do Administrador ($adminEmailDisplay). Vocês agora compartilham o mesmo banco de documentos e visualizam os mesmos gráficos consolidados em tempo real."
                            } else {
                                "Para unificar seus documentos e visualizar os gráficos consolidados em tempo real com o seu Administrador, forneça o código abaixo para ele. Uma vez aprovado por ele, tudo será sincronizado automaticamente."
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = if (currentUserDetails?.isApproved == true) Color(0xFF2E7D32) else Color(0xFF5D4037)
                        )
                        Spacer(modifier = Modifier.height(14.dp))
                        
                        Surface(
                            color = Color.White,
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, if (currentUserDetails?.isApproved == true) Color(0xFFC8E6C9) else Color(0xFFFFE0B2)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column {
                                    Text(
                                        text = "SEU CÓDIGO DE ACESSO:",
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                        color = Color.Gray
                                    )
                                    Text(
                                        text = currentUserDetails?.code ?: "DS-######",
                                        style = MaterialTheme.typography.headlineMedium.copy(
                                            fontWeight = FontWeight.ExtraBold,
                                            fontFamily = FontFamily.Monospace,
                                            letterSpacing = 1.5.sp
                                        ),
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                                Box(
                                    modifier = Modifier
                                        .background(
                                            if (currentUserDetails?.isApproved == true) Color(0xFFC8E6C9) else Color(0xFFFFE0B2),
                                            RoundedCornerShape(8.dp)
                                        )
                                        .padding(horizontal = 12.dp, vertical = 6.dp)
                                ) {
                                    Text(
                                        text = if (currentUserDetails?.isApproved == true) "CONECTADO" else "AGUARDANDO",
                                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                        color = if (currentUserDetails?.isApproved == true) Color(0xFF2E7D32) else Color(0xFFE65100)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            if (userRole == "ADMIN") {
                var codeText by remember { mutableStateOf("") }
                var actionStatus by remember { mutableStateOf<String?>(null) }
                
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)),
                    shape = RoundedCornerShape(24.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                ) {
                    Column(modifier = Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.AccountBox,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(28.dp)
                            )
                            Text(
                                text = "Gerenciamento de Códigos & Unificação",
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        
                        Text(
                            text = "Insira o código fornecido pelo usuário comum para unificá-lo ao seu projeto. Isso permitirá o compartilhamento total de documentos e unificará os dados do gráfico em tempo real.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedTextField(
                                value = codeText,
                                onValueChange = { codeText = it },
                                label = { Text("Inserir Código do Usuário") },
                                placeholder = { Text("Ex: DS-123456") },
                                modifier = Modifier.weight(1f),
                                singleLine = true,
                                shape = RoundedCornerShape(12.dp)
                            )
                            
                            Button(
                                onClick = {
                                    if (codeText.isNotBlank()) {
                                        val success = viewModel.approveUserByCode(codeText.trim(), userEmail)
                                        if (success) {
                                            actionStatus = "Código unificado com sucesso à sua rede!"
                                            codeText = ""
                                        } else {
                                            actionStatus = "Código não encontrado ou inválido."
                                        }
                                    } else {
                                        actionStatus = "Por favor, digite um código."
                                    }
                                },
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.height(56.dp).testTag("link_code_button")
                            ) {
                                Text("Unificar ⚡", fontWeight = FontWeight.Bold)
                            }
                        }
                        
                        if (actionStatus != null) {
                            Card(
                                colors = CardDefaults.cardColors(
                                    containerColor = if (actionStatus!!.contains("sucesso")) Color(0xFFE8F5E9) else MaterialTheme.colorScheme.errorContainer
                                ),
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = actionStatus!!,
                                    style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold),
                                    color = if (actionStatus!!.contains("sucesso")) Color(0xFF2E7D32) else Color(0xFFE65100),
                                    modifier = Modifier.padding(8.dp)
                                )
                            }
                        }
                        
                        // List of other users to manage
                        val myGuests = remember(registeredUsers, userEmail) {
                            if (userEmail.lowercase() == "thiago.cloud.t1986@gmail.com") {
                                registeredUsers.filter { it.role == "GUEST" }
                            } else {
                                registeredUsers.filter { it.role == "GUEST" && it.linkedAdminEmail.lowercase() == userEmail.lowercase() }
                            }
                        }
                        
                        if (myGuests.isNotEmpty()) {
                            Divider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                            Text(
                                text = "Seus Usuários Vinculados (Ative/Desative o Switch para gerenciar o acesso):",
                                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                myGuests.forEach { guest ->
                                    Card(
                                        modifier = Modifier.fillMaxWidth(),
                                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                        shape = RoundedCornerShape(14.dp),
                                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                                    ) {
                                        Column(modifier = Modifier.padding(14.dp)) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                modifier = Modifier.fillMaxWidth()
                                            ) {
                                                Column(modifier = Modifier.weight(1f)) {
                                                    Text(
                                                        text = guest.name,
                                                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
                                                        color = MaterialTheme.colorScheme.onSurface
                                                    )
                                                    Text(
                                                        text = guest.email,
                                                        style = MaterialTheme.typography.bodySmall,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                                    )
                                                    Spacer(modifier = Modifier.height(4.dp))
                                                    Row(
                                                        verticalAlignment = Alignment.CenterVertically,
                                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                                    ) {
                                                        Text(
                                                            text = "Código: ${guest.code}",
                                                            style = MaterialTheme.typography.bodySmall.copy(
                                                                fontFamily = FontFamily.Monospace,
                                                                fontWeight = FontWeight.Bold
                                                            ),
                                                            color = MaterialTheme.colorScheme.primary
                                                        )
                                                        if (userEmail.lowercase() == "thiago.cloud.t1986@gmail.com" && guest.linkedAdminEmail.isNotEmpty()) {
                                                            val networkDisplay = if (guest.linkedAdminEmail.lowercase() == "thiago.cloud.t1986@gmail.com") "adm.supremo" else guest.linkedAdminEmail.substringBefore("@")
                                                            Text(
                                                                text = "• Rede: $networkDisplay",
                                                                style = MaterialTheme.typography.bodySmall,
                                                                color = MaterialTheme.colorScheme.secondary
                                                            )
                                                        }
                                                    }
                                                }
                                                
                                                Column(
                                                    horizontalAlignment = Alignment.End,
                                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                                ) {
                                                    Row(
                                                        verticalAlignment = Alignment.CenterVertically,
                                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                                    ) {
                                                        Text(
                                                            text = if (guest.isApproved) "Acesso Ativo" else "Sem Acesso",
                                                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                                            color = if (guest.isApproved) Color(0xFF2E7D32) else Color(0xFFE65100)
                                                        )
                                                        Switch(
                                                            checked = guest.isApproved,
                                                            onCheckedChange = { isChecked ->
                                                                if (isChecked) {
                                                                    viewModel.approveUserByCode(guest.code, userEmail)
                                                                    actionStatus = "Acesso permitido para ${guest.name}!"
                                                                } else {
                                                                    viewModel.denyUserByCode(guest.code)
                                                                    actionStatus = "Acesso removido para ${guest.name}!"
                                                                }
                                                            },
                                                            modifier = Modifier.testTag("toggle_access_switch_${guest.code}")
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // INTUITIVE CLICKABLE BUTTONS (PLACED FIRST FOR HIGHEST ACCESSIBILITY & VISIBILITY)
            Text(
                text = "Ações Principais",
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                modifier = Modifier.padding(top = 4.dp)
            )

            // Button 1: Scan
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onNavigateToScan() }
                    .testTag("menu_scan_button"),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primary),
                shape = RoundedCornerShape(16.dp)
            ) {
                Row(
                    modifier = Modifier.padding(20.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .background(Color.White.copy(alpha = 0.2f), CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Default.PhotoCamera, null, tint = Color.White, modifier = Modifier.size(26.dp))
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Escanear Documento", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold, color = Color.White))
                        Text("Tirar foto ou selecionar modelo com Inteligência Artificial", style = MaterialTheme.typography.bodySmall.copy(color = Color.White.copy(alpha = 0.8f)))
                    }
                    Icon(Icons.Default.ArrowForward, null, tint = Color.White)
                }
            }

            // Button 2: Database / Search List
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onNavigateToDb() }
                    .testTag("menu_db_button"),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
                shape = RoundedCornerShape(16.dp)
            ) {
                Row(
                    modifier = Modifier.padding(20.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .background(MaterialTheme.colorScheme.secondary.copy(alpha = 0.1f), CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Default.Folder, null, tint = MaterialTheme.colorScheme.secondary, modifier = Modifier.size(26.dp))
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Consultar Documentos", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSecondaryContainer))
                        Text("Pesquisar, filtrar por categoria e gerenciar os arquivos", style = MaterialTheme.typography.bodySmall.copy(color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.8f)))
                    }
                    Icon(Icons.Default.ArrowForward, null, tint = MaterialTheme.colorScheme.onSecondaryContainer)
                }
            }

            // Button 3: Settings / Google Sync
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onNavigateToSettings() }
                    .testTag("menu_settings_button"),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.tertiaryContainer),
                shape = RoundedCornerShape(16.dp)
            ) {
                Row(
                    modifier = Modifier.padding(20.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .background(MaterialTheme.colorScheme.tertiary.copy(alpha = 0.1f), CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Default.CloudSync, null, tint = MaterialTheme.colorScheme.tertiary, modifier = Modifier.size(26.dp))
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Google Drive & Sheets", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onTertiaryContainer))
                        Text("Configurar pastas, planilhas e testar tráfego HTTP", style = MaterialTheme.typography.bodySmall.copy(color = MaterialTheme.colorScheme.onTertiaryContainer.copy(alpha = 0.8f)))
                    }
                    Icon(Icons.Default.ArrowForward, null, tint = MaterialTheme.colorScheme.onTertiaryContainer)
                }
            }

            // GRAPHIC IN FRONT (VISUAL CLIN)
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                shape = RoundedCornerShape(20.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        text = "Evolução Mensal de Gastos",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "Gráfico de despesas por mês (Data)",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    Spacer(modifier = Modifier.height(16.dp))

                    if (chartBars.isEmpty()) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(160.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "Nenhum gasto ou valor registrado.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    } else {
                        val maxValue = chartBars.maxOf { it.value }
                        val maxValWithCeiling = if (maxValue > 0) maxValue * 1.15 else 100.0
                        
                        BoxWithConstraints(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(180.dp)
                                .background(
                                    MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.2f),
                                    shape = RoundedCornerShape(12.dp)
                                )
                                .padding(12.dp)
                        ) {
                            val containerHeight = constraints.maxHeight
                            
                            // Draw Gridlines with pricing values
                            Column(
                                modifier = Modifier.fillMaxSize(),
                                verticalArrangement = Arrangement.SpaceBetween
                            ) {
                                listOf(1.0, 0.66, 0.33, 0.0).forEach { fraction ->
                                    val gridValue = maxValWithCeiling * fraction
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = if (gridValue >= 1000) "R$ ${String.format(Locale.US, "%.1fk", gridValue / 1000)}" else "R$ ${gridValue.toInt()}",
                                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                                            modifier = Modifier.width(50.dp)
                                        )
                                        Divider(
                                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.1f),
                                            thickness = 1.dp,
                                            modifier = Modifier.weight(1f)
                                        )
                                    }
                                }
                            }
                            
                            // Draw Bars on top
                            Row(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(start = 54.dp, top = 8.dp, bottom = 4.dp),
                                horizontalArrangement = Arrangement.spacedBy(16.dp),
                                verticalAlignment = Alignment.Bottom
                            ) {
                                chartBars.forEach { bar ->
                                    val barHeightFraction = if (maxValWithCeiling > 0) (bar.value / maxValWithCeiling).toFloat() else 0f
                                    val barHeightPx = (containerHeight * 0.65f * barHeightFraction)
                                    
                                    Column(
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Text(
                                            text = "R$ ${bar.value.toInt()}",
                                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold, fontSize = 9.sp),
                                            color = MaterialTheme.colorScheme.primary,
                                            maxLines = 1
                                        )
                                        Spacer(modifier = Modifier.height(4.dp))
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth(0.5f)
                                                .height(barHeightPx.dp.coerceAtLeast(4.dp))
                                                .clip(RoundedCornerShape(topStart = 6.dp, topEnd = 6.dp))
                                                .background(
                                                    Brush.verticalGradient(
                                                        colors = listOf(
                                                            MaterialTheme.colorScheme.primary,
                                                            MaterialTheme.colorScheme.primaryContainer
                                                        )
                                                    )
                                                )
                                        )
                                        Spacer(modifier = Modifier.height(4.dp))
                                        Text(
                                            text = bar.label,
                                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold, fontSize = 9.sp),
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1
                                        )
                                    }
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(16.dp))
                    Divider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f), thickness = 1.dp)
                    Spacer(modifier = Modifier.height(12.dp))

                    // Highest spending highlights inside individual non-truncating mini cards
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Card(
                            modifier = Modifier.weight(1f),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.15f)),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Column(modifier = Modifier.padding(10.dp)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically, 
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.TrendingUp, 
                                        contentDescription = null, 
                                        tint = MaterialTheme.colorScheme.primary, 
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Text("Mês de Pico", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = highestMonth,
                                    style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold, lineHeight = 14.sp),
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                        
                        Card(
                            modifier = Modifier.weight(1f),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.15f)),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Column(modifier = Modifier.padding(10.dp)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically, 
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.CalendarToday, 
                                        contentDescription = null, 
                                        tint = MaterialTheme.colorScheme.primary, 
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Text("Ano de Pico", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = highestYear,
                                    style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold, lineHeight = 14.sp),
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }
                }
            }

            // ANALYSIS CARD: ITENS MAIS FREQUENTES (CATEGORIAS)
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                shape = RoundedCornerShape(20.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        text = "Itens Mais Frequentes (Categorias)",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "Frequência de aparição e gasto total de cada categoria",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    Spacer(modifier = Modifier.height(16.dp))

                    if (categoryAnalytics.isEmpty()) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 16.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "Nenhuma categoria registrada com valores.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    } else {
                        Column(
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            categoryAnalytics.take(4).forEach { (catName, catTotal, extra) ->
                                val (pct, count) = extra
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.2f), RoundedCornerShape(12.dp))
                                        .padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(36.dp)
                                            .background(MaterialTheme.colorScheme.secondaryContainer, CircleShape),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = getCategoryIcon(catName),
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                    Spacer(modifier = Modifier.width(12.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                text = catName,
                                                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
                                                color = MaterialTheme.colorScheme.onSurface
                                            )
                                            Text(
                                                text = "R$ ${String.format(Locale("pt", "BR"), "%.2f", catTotal)}",
                                                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                                            )
                                        }
                                        Spacer(modifier = Modifier.height(4.dp))
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            LinearProgressIndicator(
                                                progress = { pct },
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .height(6.dp)
                                                    .clip(CircleShape),
                                                color = MaterialTheme.colorScheme.primary,
                                                trackColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)
                                            )
                                            Text(
                                                text = "$count ${if (count == 1) "item" else "itens"}",
                                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp, fontWeight = FontWeight.SemiBold),
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

// ==========================================
// SUPABASE STORAGE UPLOAD COMPONENT
// ==========================================
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SupabaseStorageUploadView(viewModel: DocSafeViewModel) {
    val context = LocalContext.current
    val isUploading by viewModel.isUploading.collectAsStateWithLifecycle()
    val uploadProgress by viewModel.uploadProgress.collectAsStateWithLifecycle()
    val uploadError by viewModel.uploadError.collectAsStateWithLifecycle()
    val uploadSuccessDoc by viewModel.uploadSuccessDoc.collectAsStateWithLifecycle()

    val supabaseUrl by viewModel.supabaseUrl.collectAsStateWithLifecycle()
    val supabaseKey by viewModel.supabaseKey.collectAsStateWithLifecycle()
    val supabaseBucket by viewModel.supabaseBucket.collectAsStateWithLifecycle()

    var editUrl by remember { mutableStateOf(supabaseUrl) }
    var editKey by remember { mutableStateOf(supabaseKey) }
    var editBucket by remember { mutableStateOf(supabaseBucket) }
    var showSettings by remember { mutableStateOf(false) }

    // Sync input states when the saved settings in ViewModel change
    LaunchedEffect(supabaseUrl, supabaseKey, supabaseBucket) {
        editUrl = supabaseUrl
        editKey = supabaseKey
        editBucket = supabaseBucket
    }

    var docTitle by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf("Receipt") }
    var selectedUri by remember { mutableStateOf<Uri?>(null) }
    var selectedFileName by remember { mutableStateOf("") }

    // File picker launcher
    val filePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        if (uri != null) {
            selectedUri = uri
            val cursor = context.contentResolver.query(uri, null, null, null, null)
            cursor?.use {
                if (it.moveToFirst()) {
                    val nameIndex = it.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME)
                    if (nameIndex >= 0) {
                        selectedFileName = it.getString(nameIndex)
                    }
                }
            }
            if (selectedFileName.isEmpty()) {
                selectedFileName = uri.lastPathSegment ?: "documento_selecionado"
            }
            if (docTitle.isEmpty()) {
                docTitle = selectedFileName.substringBeforeLast(".").replace("_", " ").replace("-", " ")
            }
        }
    }

    LaunchedEffect(Unit) {
        viewModel.clearUploadState()
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // TOP HEADER
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Enviar Documento para o Supabase Storage",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = Color(0xFF3ECF8E) // Supabase Teal Color
                )
                Text(
                    text = "Upload direto e seguro para seu bucket no Supabase.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            IconButton(
                onClick = { showSettings = !showSettings },
                modifier = Modifier.testTag("supabase_settings_toggle")
            ) {
                Icon(
                    imageVector = Icons.Default.Settings,
                    contentDescription = "Configurar Supabase",
                    tint = if (showSettings) Color(0xFF3ECF8E) else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        // COLLAPSIBLE SETTINGS PANEL
        if (showSettings) {
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = "Configuração da API do Supabase",
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    OutlinedTextField(
                        value = editUrl,
                        onValueChange = { editUrl = it },
                        label = { Text("Supabase Project URL") },
                        placeholder = { Text("https://your-project.supabase.co") },
                        modifier = Modifier.fillMaxWidth().testTag("supabase_url_input"),
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp)
                    )

                    OutlinedTextField(
                        value = editKey,
                        onValueChange = { editKey = it },
                        label = { Text("API Anon Key / Service Key") },
                        placeholder = { Text("eyJhbGciOi...") },
                        modifier = Modifier.fillMaxWidth().testTag("supabase_key_input"),
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp)
                    )

                    OutlinedTextField(
                        value = editBucket,
                        onValueChange = { editBucket = it },
                        label = { Text("Storage Bucket Name") },
                        placeholder = { Text("documents") },
                        modifier = Modifier.fillMaxWidth().testTag("supabase_bucket_input"),
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp)
                    )

                    Button(
                        onClick = {
                            viewModel.saveSupabaseSettings(editUrl, editKey, editBucket)
                            showSettings = false
                            android.widget.Toast.makeText(context, "Configurações atualizadas!", android.widget.Toast.LENGTH_SHORT).show()
                        },
                        modifier = Modifier.fillMaxWidth().testTag("supabase_save_settings_btn"),
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF3ECF8E)),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text("Salvar Credenciais", color = Color.White, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        // IF NOT CONFIGURED, WARN USER BUT STILL ALLOW SIMULATION
        val isConfigured = supabaseUrl.isNotBlank() && !supabaseUrl.contains("YOUR_PROJECT") && supabaseKey.isNotBlank() && !supabaseKey.contains("YOUR_ANON")
        if (!isConfigured && !showSettings) {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.2f)),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.3f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Default.Info,
                        contentDescription = "Simulado",
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Modo de Demonstração Ativo",
                            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold)
                        )
                        Text(
                            text = "Como as credenciais não foram inseridas, o app simulará o upload de forma realista. Clique no ícone de engrenagem acima para conectar seu Supabase real!",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        // CARD FOR FILE SELECTION
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { if (!isUploading) filePickerLauncher.launch("*/*") }
                .testTag("supabase_file_select_card"),
            colors = CardDefaults.cardColors(
                containerColor = if (selectedUri != null) Color(0xFF3ECF8E).copy(alpha = 0.15f)
                else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f)
            ),
            border = BorderStroke(
                width = 1.dp,
                color = if (selectedUri != null) Color(0xFF3ECF8E) else MaterialTheme.colorScheme.outlineVariant
            )
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = if (selectedUri != null) Icons.Default.CloudDone else Icons.Default.CloudUpload,
                    contentDescription = null,
                    tint = if (selectedUri != null) Color(0xFF3ECF8E) else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(48.dp)
                )

                if (selectedUri != null) {
                    Text(
                        text = "Arquivo Selecionado:",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = selectedFileName,
                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
                        textAlign = TextAlign.Center,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "Clique para alterar o arquivo",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color(0xFF3ECF8E)
                    )
                } else {
                    Text(
                        text = "Clique para selecionar um arquivo",
                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
                        textAlign = TextAlign.Center,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "Suporta PDF, Imagens, Documentos de Texto, etc.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        if (selectedUri != null) {
            // DOCUMENT DETAILS FORM
            OutlinedTextField(
                value = docTitle,
                onValueChange = { docTitle = it },
                label = { Text("Título do Documento") },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("supabase_doc_title_input"),
                singleLine = true,
                shape = RoundedCornerShape(12.dp)
            )

            Text(
                text = "Selecione a Categoria:",
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            // Category choice chips
            val categories = listOf(
                "Receipt" to "Recibo",
                "Invoice" to "Fatura",
                "Contract" to "Contrato",
                "Identity" to "Identidade",
                "Other" to "Outros"
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                categories.forEach { (key, label) ->
                    val isSelected = selectedCategory == key
                    FilterChip(
                        selected = isSelected,
                        onClick = { selectedCategory = key },
                        label = { Text(label) },
                        leadingIcon = if (isSelected) {
                            { Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(16.dp)) }
                        } else null,
                        shape = RoundedCornerShape(12.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            // PROGRESS BAR IF UPLOADING
            if (isUploading) {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "Enviando arquivo...",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "${uploadProgress.toInt()}%",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFF3ECF8E)
                            )
                        }
                        LinearProgressIndicator(
                            progress = { uploadProgress / 100f },
                            modifier = Modifier.fillMaxWidth(),
                            color = Color(0xFF3ECF8E),
                            trackColor = MaterialTheme.colorScheme.outlineVariant
                        )
                    }
                }
            }

            // SUCCESS MESSAGE
            if (uploadSuccessDoc != null) {
                Card(
                    colors = CardDefaults.cardColors(containerColor = Color(0xFF3ECF8E).copy(alpha = 0.15f)),
                    border = BorderStroke(1.dp, Color(0xFF3ECF8E).copy(alpha = 0.3f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Default.CloudDone, contentDescription = null, tint = Color(0xFF3ECF8E))
                            Text(
                                text = "Documento enviado para o Supabase!",
                                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        Text(
                            text = "O documento '${uploadSuccessDoc?.title}' foi carregado no Supabase Storage com sucesso e salvo no banco de dados local.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        uploadSuccessDoc?.supabaseStorageUrl?.let { url ->
                            OutlinedButton(
                                onClick = {
                                    val clipboard = context.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
                                    val clip = android.content.ClipData.newPlainText("Supabase Storage URL", url)
                                    clipboard.setPrimaryClip(clip)
                                    android.widget.Toast.makeText(context, "URL copiada!", android.widget.Toast.LENGTH_SHORT).show()
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Copiar Link do Storage")
                            }
                        }
                    }
                }
            }

            // UPLOAD / RESET BUTTONS
            if (uploadSuccessDoc == null) {
                Button(
                    onClick = {
                        viewModel.uploadFileToSupabase(selectedUri!!, docTitle, selectedCategory)
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(56.dp)
                        .testTag("supabase_upload_submit_button"),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF3ECF8E)),
                    enabled = !isUploading && docTitle.isNotBlank()
                ) {
                    Icon(Icons.Default.CloudUpload, contentDescription = null, tint = Color.White)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Fazer Upload para Nuvem (Supabase)", color = Color.White, fontWeight = FontWeight.Bold)
                }
            } else {
                Button(
                    onClick = {
                        selectedUri = null
                        selectedFileName = ""
                        docTitle = ""
                        viewModel.clearUploadState()
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(56.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF3ECF8E)),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Icon(Icons.Default.Add, contentDescription = null, tint = Color.White)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Enviar outro documento", color = Color.White, fontWeight = FontWeight.Bold)
                }
            }
        }

        if (uploadError != null) {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Default.Warning,
                        contentDescription = "Erro",
                        tint = MaterialTheme.colorScheme.error
                    )
                    Text(
                        text = uploadError ?: "",
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
            }
        }
    }
}
