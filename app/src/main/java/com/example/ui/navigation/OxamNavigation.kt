package com.example.ui.navigation

import android.app.Activity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.example.permission.OnboardingStep
import com.example.ui.haptics.ProvideOxamHaptics
import com.example.ui.screens.LoginScreen
import com.example.ui.screens.OxamMainShell
import com.example.ui.screens.PermissionsScreen
import com.example.viewmodel.OxamViewModel

object OxamRoutes {
    const val LOGIN = "login"
    const val PERMISSIONS = "permissions"
    const val DASHBOARD = "dashboard"
}

@Composable
fun OxamNavHost(
    viewModel: OxamViewModel = viewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val navController = rememberNavController()

    val deviceAdminLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK || result.resultCode == Activity.RESULT_CANCELED) {
            viewModel.refreshPermissions()
        }
    }

    val startDestination = remember {
        when {
            !uiState.isSignedIn -> OxamRoutes.LOGIN
            !uiState.isPermissionOnboardingCompleted -> OxamRoutes.PERMISSIONS
            else -> OxamRoutes.DASHBOARD
        }
    }

    LaunchedEffect(uiState.isSignedIn) {
        if (!uiState.isSignedIn && navController.currentDestination?.route != OxamRoutes.LOGIN) {
            navController.navigate(OxamRoutes.LOGIN) {
                popUpTo(0) { inclusive = true }
                launchSingleTop = true
            }
        }
    }

    ProvideOxamHaptics(hapticsEnabled = uiState.hapticsEnabled) {
        NavHost(
            navController = navController,
            startDestination = startDestination
        ) {
            composable(OxamRoutes.LOGIN) {
                LoginScreen(
                    authNotice = uiState.authNotice,
                    onGoogleSignIn = { viewModel.onGoogleSignInClicked() },
                    onContinueGuest = {
                        viewModel.continueAsGuest()
                        val next = if (uiState.isPermissionOnboardingCompleted) {
                            OxamRoutes.DASHBOARD
                        } else {
                            OxamRoutes.PERMISSIONS
                        }
                        if (navController.currentDestination?.route != next) {
                            navController.navigate(next) {
                                popUpTo(OxamRoutes.LOGIN) { inclusive = true }
                                launchSingleTop = true
                            }
                        }
                    },
                    onDismissNotice = { viewModel.dismissAuthNotice() }
                )
            }

            composable(OxamRoutes.PERMISSIONS) {
                val canReturnToDashboard = navController.previousBackStackEntry?.destination?.route == OxamRoutes.DASHBOARD
                PermissionsScreen(
                    uiState = uiState,
                    onRefreshPermissions = { viewModel.refreshPermissions() },
                    onOpenAccessibility = { viewModel.openAccessibilitySettings() },
                    onOpenRestrictedSettings = { viewModel.openRestrictedSettings() },
                    onOpenUsageAccess = { viewModel.openUsageAccessSettings() },
                    onOpenBatteryOptimization = { viewModel.openBatteryOptimizationSettings() },
                    onOpenOemBackgroundSettings = { viewModel.openOemBackgroundSettings() },
                    onMarkNotificationsRequested = { viewModel.markNotificationsRequested() },
                    onOpenNotificationSettings = { viewModel.openNotificationSettings() },
                    onLaunchDeviceAdmin = {
                        deviceAdminLauncher.launch(viewModel.buildDeviceAdminIntent())
                    },
                    onSelectStep = { step -> viewModel.setOnboardingStep(step) },
                    onSkipOptionalSetup = { viewModel.skipOptionalOnboardingSetup() },
                    onConfirmRestrictedBlocked = { viewModel.confirmRestrictedSettingsBlocked() },
                    onDismissRestrictedBlocked = { viewModel.dismissRestrictedSettingsConfirmation() },
                    onDismissNavigationNotice = { viewModel.dismissSettingsNavigationNotice() },
                    onBack = if (canReturnToDashboard) {
                        { navController.popBackStack() }
                    } else {
                        null
                    },
                    onContinueToApp = {
                        viewModel.completePermissionOnboarding()
                        if (canReturnToDashboard) {
                            navController.popBackStack()
                        } else if (navController.currentDestination?.route != OxamRoutes.DASHBOARD) {
                            navController.navigate(OxamRoutes.DASHBOARD) {
                                popUpTo(OxamRoutes.PERMISSIONS) { inclusive = true }
                                launchSingleTop = true
                            }
                        }
                    }
                )
            }

            composable(OxamRoutes.DASHBOARD) {
                OxamMainShell(
                    uiState = uiState,
                    viewModel = viewModel,
                    onNavigateToPermissions = { targetStep ->
                        if (targetStep != null) {
                            viewModel.setOnboardingStep(targetStep)
                        } else if (uiState.revokedPermissionTitles.isNotEmpty()) {
                            viewModel.setOnboardingStep(OnboardingStep.CHECK_PERMISSIONS)
                        }
                        if (navController.currentDestination?.route != OxamRoutes.PERMISSIONS) {
                            navController.navigate(OxamRoutes.PERMISSIONS) {
                                launchSingleTop = true
                            }
                        }
                    },
                    onLaunchDeviceAdmin = {
                        deviceAdminLauncher.launch(viewModel.buildDeviceAdminIntent())
                    }
                )
            }
        }
    }
}
