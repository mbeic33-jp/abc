package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.di.AppContainer
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.workspace.WorkspaceScreen
import com.example.ui.theme.MtzAnalyzerTheme
import com.example.ui.viewmodel.MainViewModel
import com.example.ui.viewmodel.WorkspaceViewModel

object MtzRoutes {
    const val HOME = "home"
    const val SETTINGS = "settings"
    const val WORKSPACE = "workspace/{projectId}"
    fun workspace(projectId: String) = "workspace/$projectId"
}

class MainActivity : ComponentActivity() {

    private lateinit var appContainer: AppContainer

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        appContainer = AppContainer(applicationContext)
        enableEdgeToEdge()

        setContent {
            MtzAnalyzerTheme {
                val navController = rememberNavController()
                val mainVm: MainViewModel = viewModel(
                    factory = remember {
                        MainViewModel.Factory(
                            projectRepository = appContainer.projectRepository,
                            settingsDataStore = appContainer.settingsDataStore
                        )
                    }
                )

                NavHost(
                    navController = navController,
                    startDestination = MtzRoutes.HOME
                ) {
                    composable(MtzRoutes.HOME) {
                        val homeState by mainVm.homeState.collectAsStateWithLifecycle()
                        HomeScreen(
                            uiState = homeState,
                            onSearchChange = mainVm::setSearchQuery,
                            onCreateProject = { name, desc ->
                                mainVm.createProject(name, desc) { id ->
                                    navController.navigate(MtzRoutes.workspace(id))
                                }
                            },
                            onOpenProject = { id ->
                                navController.navigate(MtzRoutes.workspace(id))
                            },
                            onDuplicateProject = mainVm::duplicateProject,
                            onDeleteProject = mainVm::deleteProject,
                            onOpenSettings = { navController.navigate(MtzRoutes.SETTINGS) },
                            onDismissMessage = mainVm::clearMessage
                        )
                    }

                    composable(
                        route = MtzRoutes.WORKSPACE,
                        arguments = listOf(navArgument("projectId") { type = NavType.StringType })
                    ) { backStackEntry ->
                        val projectId = backStackEntry.arguments?.getString("projectId") ?: return@composable
                        val workspaceVm: WorkspaceViewModel = viewModel(
                            key = "ws_$projectId",
                            factory = WorkspaceViewModel.Factory(
                                projectId = projectId,
                                repository = appContainer.projectRepository,
                                imageManager = appContainer.imageManager,
                                exportManager = appContainer.exportManager,
                                settingsDataStore = appContainer.settingsDataStore
                            )
                        )
                        val uiState by workspaceVm.state.collectAsStateWithLifecycle()
                        WorkspaceScreen(
                            uiState = uiState,
                            viewModel = workspaceVm,
                            onBack = { navController.popBackStack() }
                        )
                    }

                    composable(MtzRoutes.SETTINGS) {
                        val settings by mainVm.settingsState.collectAsStateWithLifecycle()
                        SettingsScreen(
                            settings = settings,
                            onSave = mainVm::updateSettings,
                            onBack = { navController.popBackStack() }
                        )
                    }
                }
            }
        }
    }
}
