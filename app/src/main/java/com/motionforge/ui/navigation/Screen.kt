package com.motionforge.ui.navigation

/**
 * Navigation routes for MotionForge.
 */
sealed class Screen(val route: String) {
    data object ProjectList : Screen("project_list")
    data object Editor : Screen("editor/{projectId}") {
        fun createRoute(projectId: String) = "editor/$projectId"
        const val ARG_PROJECT_ID = "projectId"
    }
    data object Export : Screen("export/{projectId}") {
        fun createRoute(projectId: String) = "export/$projectId"
    }
    data object Settings : Screen("settings")
}

/**
 * Bottom navigation items.
 */
enum class BottomNavItem(
    val route: String,
    val label: String
) {
    PROJECTS("project_list", "Projects"),
    EDITOR("editor", "Editor"),
    SETTINGS("settings", "Settings")
}
