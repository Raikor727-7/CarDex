package com.example.cargo.ui

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import com.example.cargo.api.VehicleRecognitionService
import com.example.cargo.db.fb.FBDatabase

class MainViewModelFactory(
    private val db: FBDatabase,
    private val service: VehicleRecognitionService,
    private val appContext: Context
) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        if (modelClass.isAssignableFrom(MainViewModel::class.java)) {
            return MainViewModel(db, service, appContext) as T
        }
        throw IllegalArgumentException("Unknown ViewModel class")
    }
}
