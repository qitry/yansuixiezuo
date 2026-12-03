package com.yansui.writer.ui.navigation

import android.net.Uri

sealed class NavRoutes(val route: String) {
    data object Home : NavRoutes("home")
    data object Viewer : NavRoutes("viewer?uri={uri}") {
        fun createRoute(uri: String) = "viewer?uri=${Uri.encode(uri)}"
    }
    data object Settings : NavRoutes("settings")
    data object About : NavRoutes("about")
    data object CrashLog : NavRoutes("crash_log")
    data object Acknowledgements : NavRoutes("acknowledgements")
    data object Permissions : NavRoutes("permissions")
    data object Privacy : NavRoutes("privacy")
    data object Onboarding : NavRoutes("onboarding")
    data object Editor : NavRoutes("editor?uri={uri}") {
        fun createRoute(uri: String) = "editor?uri=${Uri.encode(uri)}"
    }
}
