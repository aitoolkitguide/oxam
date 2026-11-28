package com.example.ui.navigation

import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.example.ui.haptics.LocalHapticFeedbackManager
import com.example.ui.haptics.rememberHapticFeedbackManager
import com.example.ui.screens.LoginScreen
import com.example.ui.screens.OxamMainShell
import com.example.ui.screens.PermissionsScreen
import com.example.viewmodel.OxamViewModel

object OxamRoutes {
    const val LOGIN = "login"
    const val PERMISSIONS = "permissions"
    const val MAIN_TIMER = "main_timer"
}

@Composable
fun OxamNavHost(
    navController: NavHostController = rememberNavController(),
    viewModel: OxamViewModel = viewModel(),
    returnToDashboardSignal: Int = 0,
    openEmergencySignal: Int = 0
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val hapticManager = rememberHapticFeedbackManager()

    LaunchedEffect(Unit) {
        viewModel.initializeSession(context)
    }

    LaunchedEffect(returnToDashboardSignal, openEmergencySignal) {
        if ((returnToDashboardSignal > 0 || openEmergencySignal > 0) &&
            uiState.requiredPermissionsGranted
        ) {
            navController.navigate(OxamRoutes.MAIN_TIMER) {
                launchSingleTop = true
                popUpTo(OxamRoutes.LOGIN) { inclusive = false }
            }
        }
    }

    CompositionLocalProvider(LocalHapticFeedbackManager provides hapticManager) {
        NavHost(
            navController = navController,
            startDestination = OxamRoutes.LOGIN,
            enterTransition = {
                slideIntoContainer(
                    towards = AnimatedContentTransitionScope.SlideDirection.Start,
                    animationSpec = tween(240)
                ) + fadeIn(animationSpec = tween(200))
            },
            exitTransition = {
                slideOutOfContainer(
                    towards = AnimatedContentTransitionScope.SlideDirection.Start,
                    animationSpec = tween(240)
                ) + fadeOut(animationSpec = tween(160))
            },
            popEnterTransition = {
                slideIntoContainer(
                    towards = AnimatedContentTransitionScope.SlideDirection.End,
                    animationSpec = tween(240)
                ) + fadeIn(animationSpec = tween(200))
            },
            popExitTransition = {
                slideOutOfContainer(
                    towards = AnimatedContentTransitionScope.SlideDirection.End,
                    animationSpec = tween(240)
                ) + fadeOut(animationSpec = tween(160))
            }
        ) {
            // Screen 1: Google Authentication (UI-Only Placeholder, ready for Supabase Auth)
            composable(OxamRoutes.LOGIN) {
                LoginScreen(
                    isLoading = uiState.isAuthLoading,
                    noticeMessage = uiState.authNoticeMessage,
                    onGoogleSignInClick = { viewModel.onGoogleSignInClicked() },
                    onDismissNotice = { viewModel.dismissAuthNotice() },
                    onContinueToPermissions = {
                        navController.navigate(OxamRoutes.PERMISSIONS) {
                            launchSingleTop = true
                        }
                    }
                )
            }

            // Screen 2: Permissions Setup (Accessibility, Usage Access, Device Admin, Battery)
            composable(OxamRoutes.PERMISSIONS) {
                PermissionsScreen(
                    uiState = uiState,
                    onRefreshPermissions = { viewModel.refreshSystemPermissions(context) },
                    onOpenAccessibilitySettings = { viewModel.openAccessibilitySettings(context) },
                    onOpenUsageAccessSettings = { viewModel.openUsageAccessSettings(context) },
                    onOpenBatteryOptimizationSettings = { viewModel.openBatteryOptimizationSettings(context) },
                    buildDeviceAdminIntent = { viewModel.buildDeviceAdminIntent(context) },
                    onAllRequiredPermissionsVerified = {
                        navController.navigate(OxamRoutes.MAIN_TIMER) {
                            launchSingleTop = true
                            popUpTo(OxamRoutes.PERMISSIONS) { inclusive = true }
                        }
                    },
                    onOpenAppInfoForRestrictedSettings = { viewModel.openAppInfoForRestrictedSettings(context) },
                    onOpenOemBackgroundSettings = { viewModel.openOemBackgroundSettings(context) }
                )
            }

            // Screen 3: 4-Tab Oxam Main Shell (Home, My Apps, Activity, Settings)
            composable(OxamRoutes.MAIN_TIMER) {
                OxamMainShell(
                    uiState = uiState,
                    onRefreshPermissions = { viewModel.refreshSystemPermissions(context) },
                    onToggleProtection = { viewModel.onProtectionToggleFromUi(context) },
                    onResetTimer = { viewModel.resetProtectionTimer(context) },
                    onSelectDurationMinutes = { minutes ->
                        viewModel.selectDurationMinutes(context, minutes)
                    },
                    onOpenPermissionsSetup = {
                        navController.navigate(OxamRoutes.PERMISSIONS) {
                            launchSingleTop = true
                            popUpTo(OxamRoutes.MAIN_TIMER) { inclusive = true }
                        }
                    },
                    onOpenAccessibilitySettings = { viewModel.openAccessibilitySettings(context) },
                    onOpenUsageAccessSettings = { viewModel.openUsageAccessSettings(context) },
                    onOpenBatteryOptimizationSettings = { viewModel.openBatteryOptimizationSettings(context) },
                    onOpenAppInfoForRestrictedSettings = { viewModel.openAppInfoForRestrictedSettings(context) },
                    onOpenOemBackgroundSettings = { viewModel.openOemBackgroundSettings(context) },
                    buildDeviceAdminIntent = { viewModel.buildDeviceAdminIntent(context) },
                    onRunRecoveryCheck = { viewModel.runRecoveryCheck(context) },
                    onConfirmEmergencyUnlock = { viewModel.confirmEmergencyUnlock() },
                    onConfirmEndSessionViaPolicy = { viewModel.confirmEndSessionViaPolicy(context) },
                    onDismissEmergencySheet = { viewModel.dismissEmergencySheet() },
                    onRelockImmediately = { viewModel.relockImmediately() },
                    onStartFocusMode = { mins -> viewModel.startFocusMode(mins) },
                    onLoadInstalledApps = { viewModel.loadInstalledApps(context) },
                    onAddSelectedInstalledApps = { candidates ->
                        viewModel.addSelectedInstalledApps(context, candidates)
                    },
                    onToggleAppBlock = viewModel::toggleAppBlock,
                    onRemoveProtectedApp = { appId -> viewModel.removeProtectedApp(context, appId) },
                    onClearMyAppsFeedback = { viewModel.clearMyAppsFeedback() },
                    onSetLimitAlertsEnabled = { enabled -> viewModel.setLimitAlertsEnabled(context, enabled) },
                    onSetStrictLockActive = { active -> viewModel.setStrictLockActive(active) },
                    onRequestEmergencyUnlock = { viewModel.onEmergencyUnlockClicked() },
                    onSignOut = {
                        viewModel.signOut(context) {
                            navController.navigate(OxamRoutes.LOGIN) {
                                popUpTo(0) { inclusive = true }
                            }
                        }
                    }
                )
            }
        }
    }
}
