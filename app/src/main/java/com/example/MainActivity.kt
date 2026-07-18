package com.example

import android.app.Application
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.room.Room
import com.example.data.AppDatabase
import com.example.data.DocumentRepository
import com.example.ui.DocSafeApp
import com.example.ui.DocSafeViewModel
import com.example.ui.theme.MyApplicationTheme

class MainActivity : ComponentActivity() {

    private val database by lazy {
        Room.databaseBuilder(
            applicationContext,
            AppDatabase::class.java,
            "docsafe_database"
        )
        .fallbackToDestructiveMigration() // Facilitates quick database changes during development
        .build()
    }

    private val repository by lazy {
        DocumentRepository(database.documentDao())
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            MyApplicationTheme {
                // Initialize the ViewModel using our custom factory to inject the repository
                val factory = DocSafeViewModelFactory(application, repository)
                val viewModel: DocSafeViewModel = viewModel(factory = factory)

                DocSafeApp(viewModel = viewModel)
            }
        }
    }
}

class DocSafeViewModelFactory(
    private val application: Application,
    private val repository: DocumentRepository
) : ViewModelProvider.Factory {
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        if (modelClass.isAssignableFrom(DocSafeViewModel::class.java)) {
            @Suppress("UNCHECKED_CAST")
            return DocSafeViewModel(application, repository) as T
        }
        throw IllegalArgumentException("Unknown ViewModel class")
    }
}
