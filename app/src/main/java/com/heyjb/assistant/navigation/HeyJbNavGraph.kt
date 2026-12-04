package com.heyjb.assistant.navigation

import android.net.Uri
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.heyjb.assistant.ui.camera.CameraScreen
import com.heyjb.assistant.ui.dashboard.DashboardScreen
import com.heyjb.assistant.ui.dashboard.DashboardViewModel
import com.heyjb.assistant.ui.history.HistoryScreen
import com.heyjb.assistant.ui.settings.SettingsScreen

object HeyJbRoutes {
    const val DASHBOARD = "dashboard"
    const val HISTORY = "history"
    const val SETTINGS = "settings/{tab}"
    const val CAMERA = "camera/{front}/{video}"

    fun settings(tab: Int = 0) = "settings/$tab"
    fun camera(front: Boolean = false, video: Boolean = false) = "camera/$front/$video"
}

@Composable
fun HeyJbNavGraph() {
    val navController = rememberNavController()
    val dashboardViewModel: DashboardViewModel = viewModel()
    val runtimeState by dashboardViewModel.runtimeState.collectAsStateWithLifecycle()

    var capturedPhotoUri by remember { mutableStateOf<Uri?>(null) }

    NavHost(
        navController = navController,
        startDestination = HeyJbRoutes.DASHBOARD
    ) {
        composable(HeyJbRoutes.DASHBOARD) {
            DashboardScreen(
                viewModel = dashboardViewModel,
                capturedImageUri = capturedPhotoUri,
                onConsumeCapturedImage = { capturedPhotoUri = null },
                onNavigateToHistory = { navController.navigate(HeyJbRoutes.HISTORY) },
                onNavigateToSettings = { tab -> navController.navigate(HeyJbRoutes.settings(tab)) },
                onNavigateToCamera = { front, video ->
                    navController.navigate(HeyJbRoutes.camera(front, video))
                }
            )
        }

        composable(HeyJbRoutes.HISTORY) {
            HistoryScreen(
                activeConversationId = runtimeState.activeConversationId,
                onSelectConversation = { id -> dashboardViewModel.selectConversation(id) },
                onCreateNewConversation = { dashboardViewModel.startNewConversation() },
                onBack = { navController.popBackStack() }
            )
        }

        composable(
            route = HeyJbRoutes.SETTINGS,
            arguments = listOf(navArgument("tab") { type = NavType.IntType })
        ) { backStackEntry ->
            val tab = backStackEntry.arguments?.getInt("tab") ?: 0
            SettingsScreen(
                initialTab = tab,
                onBack = { navController.popBackStack() }
            )
        }

        composable(
            route = HeyJbRoutes.CAMERA,
            arguments = listOf(
                navArgument("front") { type = NavType.BoolType },
                navArgument("video") { type = NavType.BoolType }
            )
        ) { backStackEntry ->
            val front = backStackEntry.arguments?.getBoolean("front") ?: false
            val video = backStackEntry.arguments?.getBoolean("video") ?: false
            CameraScreen(
                startFrontCamera = front,
                startVideoMode = video,
                onPhotoReadyForChat = { uri -> capturedPhotoUri = uri },
                onBack = { navController.popBackStack() }
            )
        }
    }
}
