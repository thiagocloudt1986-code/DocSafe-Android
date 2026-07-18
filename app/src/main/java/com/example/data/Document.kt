package com.example.data

import androidx.room.*
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "documents")
data class Document(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val title: String,
    val category: String, // Receipt, Invoice, Contract, Personal, Identity, Other, Water, Energy, Internet, Health, Warranty, etc.
    val dateMillis: Long = System.currentTimeMillis(),
    val summary: String,
    val rawOcrText: String,
    val imageTemplateName: String? = null, // Store template image name if any
    val keyFieldsJson: String = "{}", // Moshi-encoded JSON map of key-value fields
    val isSyncedToDrive: Boolean = false,
    val isSyncedToSheets: Boolean = false,
    val driveFileId: String? = null,
    val sheetsRowIndex: Int? = null,
    val isFavorite: Boolean = false,
    val fileSizeKb: Int = (200..2500).random(), // Automatically assign a realistic size for layout analytics
    val expirationDateMillis: Long? = null, // For alert checking
    val sharedWith: String? = null, // For sharing analytics
    val amount: Double = 0.0, // Value or cost of the document (expense tracking)
    val supabaseStorageUrl: String? = null // Supabase Storage download URL
)

@Dao
interface DocumentDao {
    @Query("SELECT * FROM documents ORDER BY dateMillis DESC")
    fun getAllDocuments(): Flow<List<Document>>

    @Query("SELECT * FROM documents WHERE id = :id")
    suspend fun getDocumentById(id: Int): Document?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertDocument(document: Document): Long

    @Update
    suspend fun updateDocument(document: Document)

    @Delete
    suspend fun deleteDocument(document: Document)

    @Query("DELETE FROM documents WHERE id = :id")
    suspend fun deleteDocumentById(id: Int)
}

@Database(entities = [Document::class], version = 3, exportSchema = false)
abstract class AppDatabase : RoomDatabase() {
    abstract fun documentDao(): DocumentDao
}

class DocumentRepository(private val documentDao: DocumentDao) {
    val allDocuments: Flow<List<Document>> = documentDao.getAllDocuments()

    suspend fun getDocumentById(id: Int): Document? = documentDao.getDocumentById(id)

    suspend fun insert(document: Document): Long = documentDao.insertDocument(document)

    suspend fun update(document: Document) = documentDao.updateDocument(document)

    suspend fun deleteById(id: Int) = documentDao.deleteDocumentById(id)
}
