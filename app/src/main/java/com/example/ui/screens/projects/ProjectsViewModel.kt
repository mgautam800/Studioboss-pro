package com.example.ui.screens.projects

import android.content.Intent
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.local.ExportHistoryEntity
import com.example.data.local.ProjectEntity
import com.example.data.repository.ProjectRepository
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.io.File

class ProjectsViewModel(
    private val projectRepository: ProjectRepository
) : ViewModel() {

    val projects: StateFlow<List<ProjectEntity>> = projectRepository.allProjects
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val recentProjects: StateFlow<List<ProjectEntity>> = projectRepository.recentProjects
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val exports: StateFlow<List<ExportHistoryEntity>> = projectRepository.allExports
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    fun renameProject(id: Long, newName: String) {
        viewModelScope.launch { projectRepository.renameProject(id, newName) }
    }

    fun duplicateProject(project: ProjectEntity) {
        viewModelScope.launch { projectRepository.duplicateProject(project) }
    }

    fun deleteProject(project: ProjectEntity) {
        viewModelScope.launch { projectRepository.deleteProject(project) }
    }

    fun deleteExport(export: ExportHistoryEntity) {
        viewModelScope.launch { projectRepository.deleteExport(export) }
    }

    fun clearExportHistory() {
        viewModelScope.launch { projectRepository.clearExports() }
    }

    fun buildShareIntent(export: ExportHistoryEntity): Intent? {
        val file = File(export.filePath)
        if (!file.exists()) return null
        val mime = when (export.format.uppercase()) {
            "PNG" -> "image/png"
            "JPG", "JPEG" -> "image/jpeg"
            "MP4" -> "video/mp4"
            "M4A" -> "audio/mp4"
            else -> "audio/wav"
        }
        return projectRepository.createShareIntent(file, mime)
    }

    companion object {
        fun factory(projectRepository: ProjectRepository): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    return ProjectsViewModel(projectRepository) as T
                }
            }
    }
}
