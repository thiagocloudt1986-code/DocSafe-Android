package com.example.data

import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.RequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.ResponseBody
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import retrofit2.http.*
import java.util.concurrent.TimeUnit

// ==========================================
// GEMINI API MODELS & SERVICE
// ==========================================

@JsonClass(generateAdapter = true)
data class GeminiRequest(
    val contents: List<GeminiContent>,
    val generationConfig: GeminiGenerationConfig? = null
)

@JsonClass(generateAdapter = true)
data class GeminiContent(
    val parts: List<GeminiPart>
)

@JsonClass(generateAdapter = true)
data class GeminiPart(
    val text: String? = null,
    val inlineData: GeminiInlineData? = null
)

@JsonClass(generateAdapter = true)
data class GeminiInlineData(
    val mimeType: String,
    val data: String // Base64 encoded string
)

@JsonClass(generateAdapter = true)
data class GeminiGenerationConfig(
    val responseMimeType: String? = null,
    val temperature: Float? = null
)

@JsonClass(generateAdapter = true)
data class GeminiResponse(
    val candidates: List<GeminiCandidate>? = null
)

@JsonClass(generateAdapter = true)
data class GeminiCandidate(
    val content: GeminiContent? = null
)

interface GeminiApiService {
    @POST("v1beta/models/gemini-3.5-flash:generateContent")
    suspend fun generateContent(
        @Query("key") apiKey: String,
        @Body request: GeminiRequest
    ): GeminiResponse
}

// ==========================================
// GOOGLE DRIVE API MODELS & SERVICE
// ==========================================

@JsonClass(generateAdapter = true)
data class DriveFileMetadata(
    val name: String,
    val mimeType: String? = null,
    val parents: List<String>? = null
)

@JsonClass(generateAdapter = true)
data class DriveFileResponse(
    val id: String,
    val name: String,
    val mimeType: String? = null
)

@JsonClass(generateAdapter = true)
data class DriveFileListResponse(
    val files: List<DriveFileResponse>
)

interface GoogleDriveApiService {
    @GET("drive/v3/files")
    suspend fun searchFiles(
        @Header("Authorization") authHeader: String,
        @Query("q") query: String,
        @Query("spaces") spaces: String = "drive"
    ): DriveFileListResponse

    @POST("drive/v3/files")
    suspend fun createMetadata(
        @Header("Authorization") authHeader: String,
        @Body metadata: DriveFileMetadata
    ): DriveFileResponse

    @PATCH("upload/drive/v3/files/{fileId}")
    suspend fun uploadContent(
        @Header("Authorization") authHeader: String,
        @Path("fileId") fileId: String,
        @Query("uploadType") uploadType: String = "media",
        @Body content: RequestBody
    ): DriveFileResponse
}

// ==========================================
// GOOGLE SHEETS API MODELS & SERVICE
// ==========================================

@JsonClass(generateAdapter = true)
data class SheetsAppendRequest(
    val range: String,
    val majorDimension: String = "ROWS",
    val values: List<List<String>>
)

@JsonClass(generateAdapter = true)
data class SheetsAppendResponse(
    val spreadsheetId: String,
    val tableRange: String? = null,
    val updates: SheetsUpdates? = null
)

@JsonClass(generateAdapter = true)
data class SheetsUpdates(
    val spreadSheetId: String? = null,
    val updatedRange: String? = null,
    val updatedRows: Int? = null,
    val updatedColumns: Int? = null,
    val updatedCells: Int? = null
)

interface GoogleSheetsApiService {
    @POST("v4/spreadsheets/{spreadsheetId}/values/{range}:append")
    suspend fun appendValues(
        @Header("Authorization") authHeader: String,
        @Path("spreadsheetId") spreadsheetId: String,
        @Path("range") range: String,
        @Query("valueInputOption") valueInputOption: String = "USER_ENTERED",
        @Body request: SheetsAppendRequest
    ): SheetsAppendResponse
}

// ==========================================
// RETROFIT CLIENT PROVIDER
// ==========================================

object RetrofitClient {
    private val okHttpClient = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .build()

    val geminiService: GeminiApiService by lazy {
        Retrofit.Builder()
            .baseUrl("https://generativelanguage.googleapis.com/")
            .client(okHttpClient)
            .addConverterFactory(MoshiConverterFactory.create())
            .build()
            .create(GeminiApiService::class.java)
    }

    val googleDriveService: GoogleDriveApiService by lazy {
        Retrofit.Builder()
            .baseUrl("https://www.googleapis.com/")
            .client(okHttpClient)
            .addConverterFactory(MoshiConverterFactory.create())
            .build()
            .create(GoogleDriveApiService::class.java)
    }

    val googleSheetsService: GoogleSheetsApiService by lazy {
        Retrofit.Builder()
            .baseUrl("https://sheets.googleapis.com/")
            .client(okHttpClient)
            .addConverterFactory(MoshiConverterFactory.create())
            .build()
            .create(GoogleSheetsApiService::class.java)
    }
}
