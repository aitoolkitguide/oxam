package com.example.ui.navigation

import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.example.ui.screens.AnalyticsScreen
import com.example.ui.screens.HomeDashboardScreen
import com.example.ui.screens.LoginScreen
import com.example.ui.screens.OnboardingScreen
import com.example.ui.screens.PaywallScreen
import com.example.ui.screens.PermissionsScreen
import com.example.ui.screens.SettingsProfileScreen
import com.example.viewmodel.OxamViewModel

object OxamRoutes {
    const val ONBOARDING = "onboarding"
    const val PERMISSIONS = "permissions"
    const val LOGIN = "login"
    const val DASHBOARD = "dashboard"
    const val ANALYTICS = "analytics"
    const val PAYWALL = "paywall"
    const val SETTINGS = "settings"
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

    LaunchedEffect(Unit) {
        viewModel.hydrateFromSecureStore(context)
    }

    LaunchedEffect(returnToDashboardSignal) {
        if (returnToDashboardSignal > 0) {
            navController.navigate(OxamRoutes.DASHBOARD) {
                popUpTo(0) { inclusive = true }
            }
        }
    }

    LaunchedEffect(openEmergencySignal) {
        if (openEmergencySignal > 0) {
            navController.navigate(OxamRoutes.DASHBOARD) {
                popUpTo(0) { inclusive = true }
            }
            val showCooling = viewModel.onEmergencyUnlockClicked()
            if (!showCooling) {
                navController.navigate(OxamRoutes.PAYWALL)
            }
        }
    }

    NavHost(
        navController = navController,
        startDestination = OxamRoutes.ONBOARDING,
        enterTransition = {
            slideIntoContainer(
                towards = AnimatedContentTransitionScope.SlideDirection.Start,
                animationSpec = tween(260)
            ) + fadeIn(animationSpec = tween(220))
        },
        exitTransition = {
            slideOutOfContainer(
                towards = AnimatedContentTransitionScope.SlideDirection.Start,
                animationSpec = tween(260)
            ) + fadeOut(animationSpec = tween(180))
        },
        popEnterTransition = {
            slideIntoContainer(
                towards = AnimatedContentTransitionScope.SlideDirection.End,
                animationSpec = tween(260)
            ) + fadeIn(animationSpec = tween(220))
        },
        popExitTransition = {
            slideOutOfContainer(
                towards = AnimatedContentTransitionScope.SlideDirection.End,
                animationSpec = tween(260)
            ) + fadeOut(animationSpec = tween(180))
        }
    ) {
        composable(OxamRoutes.ONBOARDING) {
            OnboardingScreen(
                onGetStarted = {
                    navController.navigate(OxamRoutes.PERMISSIONS)
                }
            )
        }

        composable(OxamRoutes.PERMISSIONS) {
            PermissionsScreen(
                uiState = uiState,
                onRefreshPermissions = { viewModel.refreshSystemPermissions(context) },
                onOpenAccessibilitySettings = { viewModel.openAccessibilitySettings(context) },
                onOpenUsageAccessSettings = { viewModel.openUsageAccessSettings(context) },
                buildDeviceAdminIntent = { viewModel.buildDeviceAdminIntent(context) },
                onContinueToLogin = {
                    navController.navigate(OxamRoutes.LOGIN)
                },
                onBack = { navController.popBackStack() }
            )
        }

        composable(OxamRoutes.LOGIN) {
            LoginScreen(
                onGoogleSignIn = {
                    viewModel.loginWithGoogle()
                    navController.navigate(OxamRoutes.DASHBOARD) {
                        popUpTo(OxamRoutes.ONBOARDING) { inclusive = true }
                    }
                },
                onPhoneOtpSignIn = { phone ->
                    viewModel.loginWithPhoneOtp(phone)
                    navController.navigate(OxamRoutes.DASHBOARD) {
                        popUpTo(OxamRoutes.ONBOARDING) { inclusive = true }
                    }
                }
            )
        }

        composable(OxamRoutes.DASHBOARD) {
            HomeDashboardScreen(
                uiState = uiState,
                onRefreshPermissions = { viewModel.refreshSystemPermissions(context) },
                onOpenAccessibilitySettings = { viewModel.openAccessibilitySettings(context) },
                onToggleAppBlock = viewModel::toggleAppBlock,
                onToggleStrictLock = viewModel::setStrictLockActive,
                onSelectFocusPreset = viewModel::selectFocusPreset,
                onSelectDailyLimit = { mins -> viewModel.setDailyLimitMinutes(context, mins) },
                onEmergencyUnlockClick = {
                    val showCooling = viewModel.onEmergencyUnlockClicked()
                    if (!showCooling) {
                        navController.navigate(OxamRoutes.PAYWALL)
                    }
                },
                onConfirmEmergencyUnlock = viewModel::confirmEmergencyUnlock,
                onDismissEmergencySheet = viewModel::dismissEmergencySheet,
                onRelockImmediately = viewModel::relockImmediately,
                onOpenAnalytics = { navController.navigate(OxamRoutes.ANALYTICS) },
                onOpenPaywall = { navController.navigate(OxamRoutes.PAYWALL) },
                onOpenSettings = { navController.navigate(OxamRoutes.SETTINGS) }
            )
        }

        composable(OxamRoutes.ANALYTICS) {
            AnalyticsScreen(
                uiState = uiState,
                onSelectRange = viewModel::selectAnalyticsRange,
                onBack = { navController.popBackStack() }
            )
        }

        composable(
            route = OxamRoutes.PAYWALL,
            enterTransition = {
                slideIntoContainer(
                    towards = AnimatedContentTransitionScope.SlideDirection.Up,
                    animationSpec = tween(280)
                ) + fadeIn(animationSpec = tween(220))
            },
            popExitTransition = {
                slideOutOfContainer(
                    towards = AnimatedContentTransitionScope.SlideDirection.Down,
                    animationSpec = tween(260)
                ) + fadeOut(animationSpec = tween(180))
            }
        ) {
            PaywallScreen(
                uiState = uiState,
                onSelectPlan = viewModel::selectSubscriptionPlan,
                onPurchaseSuccess = viewModel::activateProSubscription,
                onClose = { navController.popBackStack() }
            )
        }

        composable(OxamRoutes.SETTINGS) {
            SettingsProfileScreen(
                uiState = uiState,
                onRefreshPermissions = { viewModel.refreshSystemPermissions(context) },
                onOpenBatteryOptimizationSettings = { viewModel.openBatteryOptimizationSettings(context) },
                onSelectDailyLimit = { mins -> viewModel.setDailyLimitMinutes(context, mins) },
                onToggleLimitAlerts = { enabled -> viewModel.setLimitAlertsEnabled(context, enabled) },
                onTriggerMindfulAlert = { viewModel.triggerMindfulLimitNotification(context) },
                onOpenPaywall = { navController.navigate(OxamRoutes.PAYWALL) },
                onReviewPermissions = { navController.navigate(OxamRoutes.PERMISSIONS) },
                onLogout = {
                    viewModel.logout()
                    navController.navigate(OxamRoutes.LOGIN) {
                        popUpTo(0) { inclusive = true }
                    }
                },
                onBack = { navController.popBackStack() }
            )
        }
    }
}
