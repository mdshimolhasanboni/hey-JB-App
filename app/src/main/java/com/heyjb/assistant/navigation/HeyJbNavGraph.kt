package com.heyjb.assistant.navigation

import android.net.Uri
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import androidx.navigation.NavType
import com.heyjb.assistant.ui.camera.CameraScreen
import com.heyjb.assistant.ui.dashboard.DashboardScreen
import com.heyjb.assistant.ui.dashboard.DashboardViewModel
import com.heyjb.assistant.ui.settings.SettingsScreen

object HeyJbRoutes {
    const val DASHBOARD = "dashboard"
    const val SETTINGS = "settings"
    const val CAMERA = "camera/{front}/{video}"

    fun camera(front: Boolean = false, video: Boolean = false) = "camera/$front/$video"
}

@Composable
fun HeyJbNavGraph() {
    val navController = rememberNavController()
    val dashboardViewModel: DashboardViewModel = viewModel()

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
                onNavigateToSettings = { navController.navigate(HeyJbRoutes.SETTINGS) },
                onNavigateToCamera = { front, video ->
                    navController.navigate(HeyJbRoutes.camera(front, video))
                }
            )
        }

        composable(HeyJbRoutes.SETTINGS) {
            SettingsScreen(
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
