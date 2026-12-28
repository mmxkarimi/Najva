package ir.mmxkarimi.najva

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import ir.mmxkarimi.najva.ui.NajvaViewModel
import ir.mmxkarimi.najva.ui.screens.AboutScreen
import ir.mmxkarimi.najva.ui.screens.LicensesScreen
import ir.mmxkarimi.najva.ui.screens.SettingsScreen
import ir.mmxkarimi.najva.ui.theme.NajvaTheme

object NajvaRoutes {
    const val ROUTE_SETTINGS = "settings"
    const val ROUTE_ABOUT = "about"
    const val ROUTE_LICENSES = "licenses"
}

class MainActivity : ComponentActivity() {

    private var closeAfterMicGrant = false
    private var onPermissionUpdated: (() -> Unit)? = null

    private val requestMicPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        onPermissionUpdated?.invoke()
        if (granted && closeAfterMicGrant) {
            closeAfterMicGrant = false
            finish()
        } else {
            closeAfterMicGrant = false
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            NajvaTheme {
                NajvaApp(
                    onBindPermissionRefresh = { callback -> onPermissionUpdated = callback },
                    onRequestMicPermission = {
                        closeAfterMicGrant = false
                        requestMicPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                    },
                )
            }
        }
        handleMicPermissionIntent(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleMicPermissionIntent(intent)
    }

    private fun handleMicPermissionIntent(intent: Intent?) {
        if (intent?.getBooleanExtra(EXTRA_REQUEST_MIC_PERMISSION, false) == true) {
            intent.removeExtra(EXTRA_REQUEST_MIC_PERMISSION)
            val alreadyGranted = ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.RECORD_AUDIO,
            ) == PackageManager.PERMISSION_GRANTED
            if (alreadyGranted) {
                finish()
            } else {
                closeAfterMicGrant = true
                requestMicPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
            }
        }
    }

    companion object {
        const val EXTRA_REQUEST_MIC_PERMISSION = "request_mic_permission"
    }
}

@Composable
fun NajvaApp(
    viewModel: NajvaViewModel = viewModel(),
    onBindPermissionRefresh: ((() -> Unit)?) -> Unit = {},
    onRequestMicPermission: () -> Unit = {},
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val navController = rememberNavController()
    val lifecycleOwner = LocalLifecycleOwner.current

    DisposableEffect(viewModel) {
        onBindPermissionRefresh { viewModel.refreshKeyboardStatus() }
        onDispose { onBindPermissionRefresh(null) }
    }

    // Refresh real Android IME enabled/active & mic permission status on resume.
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
                onRequestMicPermission = onRequestMicPermission,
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
