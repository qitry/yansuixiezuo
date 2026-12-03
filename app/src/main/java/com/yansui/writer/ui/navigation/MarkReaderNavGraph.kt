package com.yansui.writer.ui.navigation

import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavGraphBuilder
import androidx.navigation.navArgument
import androidx.navigation.compose.composable
import com.yansui.writer.ui.screens.AboutScreen
import com.yansui.writer.ui.screens.AcknowledgementsScreen
import com.yansui.writer.ui.screens.CrashLogScreen
import com.yansui.writer.ui.screens.EditorScreen
import com.yansui.writer.ui.screens.HomeScreen
import com.yansui.writer.ui.screens.OnboardingScreen
import com.yansui.writer.ui.screens.PermissionsScreen
import com.yansui.writer.ui.screens.PrivacyScreen
import com.yansui.writer.ui.screens.SettingsScreen
import com.yansui.writer.ui.screens.ViewerScreen

@Suppress("LongMethod")
fun NavGraphBuilder.markReaderNavGraph(
    navController: NavController,
    externalUri: String?,
    onboardingCompleted: Boolean,
    editorHostHolder: com.yansui.writer.webview.EditorHostHolder? = null
) {
    composable(NavRoutes.Onboarding.route) {
        OnboardingScreen(
            onComplete = { _ ->
                navController.navigate(NavRoutes.Home.route) {
                    popUpTo(NavRoutes.Onboarding.route) { inclusive = true }
                }
            }
        )
    }

    composable(NavRoutes.Home.route) {
        HomeScreen(
            onOpenSettings = { navController.navigateToSettings() },
            onOpenViewer = { uri ->
                navController.navigate(NavRoutes.Viewer.createRoute(uri)) {
                    popUpTo(navController.graph.findStartDestination().id) { inclusive = false }
                    launchSingleTop = true
                }
            },
            onOpenEditor = { uri ->
                navController.navigate(NavRoutes.Editor.createRoute(uri))
            }
        )
    }

    composable(
        route = NavRoutes.Viewer.route,
        arguments = listOf(navArgument("uri") { nullable = true })
    ) { backStackEntry ->
        val uri = backStackEntry.arguments?.getString("uri")
            ?.takeIf { it.isNotBlank() }
            ?: externalUri
        val fileSaved by backStackEntry.savedStateHandle
            .getStateFlow("file_saved", false)
            .collectAsStateWithLifecycle()
        ViewerScreen(
            onOpenSettings = { navController.navigateToSettings() },
            onOpenEditor = { editorUri ->
                navController.navigate(NavRoutes.Editor.createRoute(editorUri))
            },
            uriString = uri,
            fileSaved = fileSaved,
            onClearFileSavedFlag = { backStackEntry.savedStateHandle["file_saved"] = false }
        )
    }

    composable(NavRoutes.Settings.route) {
        SettingsScreen(
            onNavigateBack = { navController.popBackStack() },
            onOpenAbout = {
                navController.navigate(NavRoutes.About.route) {
                    launchSingleTop = true
                }
            },
            onOpenAcknowledgements = {
                navController.navigate(NavRoutes.Acknowledgements.route) {
                    launchSingleTop = true
                }
            },
            onOpenPermissions = {
                navController.navigate(NavRoutes.Permissions.route) {
                    launchSingleTop = true
                }
            },
            onOpenPrivacy = {
                navController.navigate(NavRoutes.Privacy.route) {
                    launchSingleTop = true
                }
            },
            onOpenCrashLog = {
                navController.navigate(NavRoutes.CrashLog.route) {
                    launchSingleTop = true
                }
            }
        )
    }

    composable(NavRoutes.CrashLog.route) {
        CrashLogScreen(
            onNavigateBack = { navController.popBackStack() },
            onContinue = {
                navController.navigate(
                    if (onboardingCompleted) NavRoutes.Home.route else NavRoutes.Onboarding.route
                ) {
                    popUpTo(NavRoutes.CrashLog.route) { inclusive = true }
                }
            }
        )
    }

    composable(NavRoutes.About.route) {
        AboutScreen(
            onNavigateBack = { navController.popBackStack() },
            onOpenAcknowledgements = {
                navController.navigate(NavRoutes.Acknowledgements.route) {
                    launchSingleTop = true
                }
            }
        )
    }

    composable(NavRoutes.Acknowledgements.route) {
        AcknowledgementsScreen(onNavigateBack = { navController.popBackStack() })
    }

    composable(NavRoutes.Permissions.route) {
        PermissionsScreen(onNavigateBack = { navController.popBackStack() })
    }

    composable(NavRoutes.Privacy.route) {
        PrivacyScreen(onNavigateBack = { navController.popBackStack() })
    }

    composable(
        route = NavRoutes.Editor.route,
        arguments = listOf(navArgument("uri") { nullable = true })
    ) { backStackEntry ->
        val uri = backStackEntry.arguments?.getString("uri")
        EditorScreen(
            uriString = uri,
            onNavigateBack = { navController.popBackStack() },
            onSaveComplete = {
                navController.previousBackStackEntry?.savedStateHandle?.set("file_saved", true)
            },
            editorHostHolder = editorHostHolder
        )
    }
}

private fun NavController.navigateToSettings() {
    navigate(NavRoutes.Settings.route) {
        launchSingleTop = true
    }
}
