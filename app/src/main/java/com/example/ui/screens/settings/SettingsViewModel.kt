package com.example.ui.screens.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.preferences.SettingsRepository
import com.example.data.preferences.StudioSettings
import com.example.data.repository.ProjectRepository
import com.example.data.repository.StorageStats
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class SettingsViewModel(
    private val settingsRepository: SettingsRepository,
    private val projectRepository: ProjectRepository
) : ViewModel() {

    val settings: StateFlow<StudioSettings> = settingsRepository.settingsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), StudioSettings())

    private val _settingsLoaded = MutableStateFlow(false)
    val settingsLoaded: StateFlow<Boolean> = _settingsLoaded.asStateFlow()

    private val _storageStats = MutableStateFlow<StorageStats?>(null)
    val storageStats: StateFlow<StorageStats?> = _storageStats.asStateFlow()

    private val _statusMessage = MutableStateFlow<String?>(null)
    val statusMessage: StateFlow<String?> = _statusMessage.asStateFlow()

    init {
        refreshStorage()
        viewModelScope.launch {
            settingsRepository.settingsFlow.collect {
                if (!_settingsLoaded.value) {
                    _settingsLoaded.value = true
                }
            }
        }
    }

    fun refreshStorage() {
        viewModelScope.launch {
            _storageStats.value = projectRepository.getStorageStats()
        }
    }

    fun setDarkTheme(enabled: Boolean) {
        viewModelScope.launch { settingsRepository.setDarkTheme(enabled) }
    }

    fun setExportQuality(quality: Int) {
        viewModelScope.launch { settingsRepository.setExportQuality(quality) }
    }

    fun setDefaultResolution(resolution: String) {
        viewModelScope.launch {
            settingsRepository.setDefaultVideoResolution(resolution)
            _statusMessage.value = "Default export resolution set to $resolution"
        }
    }

    fun setAiCloudConsent(granted: Boolean) {
        viewModelScope.launch {
            settingsRepository.setAiCloudConsent(granted)
            _statusMessage.value = if (granted) {
                "Cloud AI processing enabled"
            } else {
                "Cloud AI processing disabled"
            }
        }
    }

    fun setExternalVideoEndpoint(endpoint: String): Boolean {
        val trimmed = endpoint.trim()
        if (trimmed.isNotEmpty() && !trimmed.startsWith("https://") && !trimmed.startsWith("http://")) {
            _statusMessage.value = "Endpoint URL must start with https:// or http://"
            return false
        }
        viewModelScope.launch {
            settingsRepository.setExternalVideoEndpoint(trimmed)
            _statusMessage.value = if (trimmed.isEmpty()) {
                "External video endpoint cleared"
            } else {
                "Saved external video endpoint"
            }
        }
        return true
    }

    fun clearCache() {
        viewModelScope.launch {
            projectRepository.clearCache()
            refreshStorage()
            _statusMessage.value = "Temporary cache cleared"
        }
    }

    fun clearStatusMessage() {
        _statusMessage.value = null
    }

    companion object {
        fun factory(
            settingsRepository: SettingsRepository,
            projectRepository: ProjectRepository
        ): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                return SettingsViewModel(settingsRepository, projectRepository) as T
            }
        }
    }
}
