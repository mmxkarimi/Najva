package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.example.ui.NajvaViewModel
import com.example.ui.screens.AboutScreen
import com.example.ui.screens.LicensesScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.theme.NajvaTheme

object NajvaRoutes {
    const val ROUTE_SETTINGS = "settings"
    const val ROUTE_ABOUT = "about"
    const val ROUTE_LICENSES = "licenses"
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            NajvaTheme {
                NajvaApp()
            }
        }
    }
}

@Composable
fun NajvaApp(viewModel: NajvaViewModel = viewModel()) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val navController = rememberNavController()
    val lifecycleOwner = LocalLifecycleOwner.current

    // Refresh real Android IME enabled/active status every time the user returns from system settings.
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.refreshKeyboardStatus()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    NavHost(
        navController = navController,
        startDestination = NajvaRoutes.ROUTE_SETTINGS,
        enterTransition = {
            slideIntoContainer(
                towards = AnimatedContentTransitionScope.SlideDirection.Start,
                animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
            ) + fadeIn()
        },
        exitTransition = {
            slideOutOfContainer(
                towards = AnimatedContentTransitionScope.SlideDirection.Start,
                animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
            ) + fadeOut()
        },
        popEnterTransition = {
            slideIntoContainer(
                towards = AnimatedContentTransitionScope.SlideDirection.End,
                animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
            ) + fadeIn()
        },
        popExitTransition = {
            slideOutOfContainer(
                towards = AnimatedContentTransitionScope.SlideDirection.End,
                animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
            ) + fadeOut()
        },
    ) {
        composable(NajvaRoutes.ROUTE_SETTINGS) {
            SettingsScreen(
                uiState = uiState,
                onSelectLanguage = viewModel::selectLanguage,
                onToggleHaptics = viewModel::setHapticsEnabled,
                onOpenAbout = {
                    navController.navigate(NajvaRoutes.ROUTE_ABOUT) {
                        launchSingleTop = true
                    }
                },
            )
        }
        composable(NajvaRoutes.ROUTE_ABOUT) {
            AboutScreen(
                onBack = { navController.popBackStack() },
                onOpenLicenses = {
                    navController.navigate(NajvaRoutes.ROUTE_LICENSES) {
                        launchSingleTop = true
                    }
                },
            )
        }
        composable(NajvaRoutes.ROUTE_LICENSES) {
            LicensesScreen(
                onBack = { navController.popBackStack() },
            )
        }
    }
}
