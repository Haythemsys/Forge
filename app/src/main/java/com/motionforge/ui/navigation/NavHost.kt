package com.motionforge.ui.navigation

import androidx.compose.runtime.Composable
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.navArgument
import androidx.lifecycle.viewmodel.compose.viewModel
import com.motionforge.ui.project.ProjectListScreen
import com.motionforge.ui.timeline.TimelineScreen
import com.motionforge.ui.timeline.TimelineViewModel
import com.motionforge.ui.preview.ExportScreen
import com.motionforge.ui.preview.PreviewViewModel
import com.motionforge.ui.project.SettingsScreen

@Composable
fun MotionForgeNavHost(
    navController: NavHostController,
    startDestination: String = Screen.ProjectList.route
) {
    NavHost(
        navController = navController,
        startDestination = startDestination
    ) {
        composable(Screen.ProjectList.route) {
            ProjectListScreen(
                onProjectOpen = { projectId ->
                    navController.navigate(Screen.Editor.createRoute(projectId))
                }
            )
        }

        composable(
            route = Screen.Editor.route,
            arguments = listOf(
                navArgument(Screen.Editor.ARG_PROJECT_ID) {
                    type = NavType.StringType
                    defaultValue = ""
                }
            )
        ) { backStackEntry ->
            val projectId = backStackEntry.arguments?.getString(Screen.Editor.ARG_PROJECT_ID) ?: ""
            val viewModel: TimelineViewModel = viewModel()
            TimelineScreen(
                projectId = projectId,
                viewModel = viewModel,
                onNavigateToExport = {
                    navController.navigate(Screen.Export.createRoute(projectId))
                },
                onBack = { navController.popBackStack() }
            )
        }

        composable(
            route = Screen.Export.route,
            arguments = listOf(
                navArgument("projectId") { type = NavType.StringType }
            )
        ) { backStackEntry ->
            val projectId = backStackEntry.arguments?.getString("projectId") ?: ""
            ExportScreen(
                projectId = projectId,
                onBack = { navController.popBackStack() }
            )
        }

        composable(Screen.Settings.route) {
            SettingsScreen()
        }
    }
}
