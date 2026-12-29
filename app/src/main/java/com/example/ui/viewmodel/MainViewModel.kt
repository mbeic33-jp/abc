package com.example.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.core.model.AppSettings
import com.example.core.model.ProjectSummary
import com.example.data.ProjectRepository
import com.example.data.SettingsDataStore
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class HomeUiState(
    val projects: List<ProjectSummary> = emptyList(),
    val searchQuery: String = "",
    val isLoading: Boolean = true,
    val message: String? = null
) {
    val filteredProjects: List<ProjectSummary>
        get() = if (searchQuery.isBlank()) projects else projects.filter {
            it.name.contains(searchQuery.trim(), ignoreCase = true) ||
                it.description.contains(searchQuery.trim(), ignoreCase = true)
        }
}

class MainViewModel(
    private val projectRepository: ProjectRepository,
    private val settingsDataStore: SettingsDataStore
) : ViewModel() {

    private val _searchQuery = MutableStateFlow("")
    private val _message = MutableStateFlow<String?>(null)

    val homeState: StateFlow<HomeUiState> = combine(
        projectRepository.summaries,
        _searchQuery,
        _message
    ) { list, query, msg ->
        HomeUiState(
            projects = list,
            searchQuery = query,
            isLoading = false,
            message = msg
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = HomeUiState()
    )

    val settingsState: StateFlow<AppSettings> = settingsDataStore.settingsFlow.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = AppSettings()
    )

    fun setSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun clearMessage() {
        _message.value = null
    }

    fun createProject(name: String, description: String, onCreated: (String) -> Unit) {
        viewModelScope.launch {
            val project = projectRepository.createProject(name, description)
            onCreated(project.id)
        }
    }

    fun duplicateProject(id: String) {
        viewModelScope.launch {
            val copy = projectRepository.duplicateProject(id)
            _message.value = if (copy != null) "نسخه کپی پروژه ایجاد شد." else "کپی پروژه ناموفق بود."
        }
    }

    fun deleteProject(id: String) {
        viewModelScope.launch {
            projectRepository.deleteProject(id)
            _message.value = "پروژه حذف شد."
        }
    }

    fun updateSettings(settings: AppSettings) {
        viewModelScope.launch {
            settingsDataStore.updateSettings(settings)
            _message.value = "تنظیمات ذخیره شد."
        }
    }

    class Factory(
        private val projectRepository: ProjectRepository,
        private val settingsDataStore: SettingsDataStore
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return MainViewModel(projectRepository, settingsDataStore) as T
        }
    }
}
