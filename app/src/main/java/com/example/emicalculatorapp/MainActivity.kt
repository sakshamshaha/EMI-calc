package com.example.emicalculatorapp

import android.animation.ObjectAnimator
import android.os.Build
import android.os.Bundle
import android.view.View
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.TransformOrigin
import androidx.core.animation.doOnEnd
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.interpolator.view.animation.FastOutSlowInInterpolator
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.emicalculatorapp.data.settings.NumberFormatStyle
import com.example.emicalculatorapp.data.settings.SettingsRepository
import com.example.emicalculatorapp.ui.getstarted.GetStartedScreen
import com.example.emicalculatorapp.ui.navigation.MainAppScaffold
import com.example.emicalculatorapp.ui.theme.EMIverseTheme
import com.example.emicalculatorapp.ui.theme.LocalReduceMotion
import com.example.emicalculatorapp.viewmodel.EMIViewModel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.graphics.Color
import java.util.concurrent.atomic.AtomicBoolean

enum class ScreenState {
    LOADING,
    GET_STARTED,
    MAIN_APP
}

class MainActivity : ComponentActivity() {

    private val isDataStoreReady = AtomicBoolean(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        val splashScreen = installSplashScreen()
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val settingsRepository = SettingsRepository(applicationContext)

        // Hold splash screen until first-launch state is resolved from DataStore asynchronously
        splashScreen.setKeepOnScreenCondition {
            !isDataStoreReady.get()
        }

        lifecycleScope.launch {
            try {
                withTimeoutOrNull(1500L) {
                    settingsRepository.isFirstLaunchFlow.first()
                }
            } catch (_: Exception) {}
            isDataStoreReady.set(true)
        }

        setContent {
            val coroutineScope = rememberCoroutineScope()
            val sharedViewModel: EMIViewModel = viewModel()

            val isFirstLaunchNullable by settingsRepository.isFirstLaunchFlow.collectAsStateWithLifecycle(initialValue = null)

            val effectsLevel by settingsRepository.effectsLevelFlow.collectAsStateWithLifecycle(initialValue = settingsRepository.defaultEffectsLevel)
            val numberFormat by settingsRepository.numberFormatFlow.collectAsStateWithLifecycle(initialValue = NumberFormatStyle.INDIAN)
            val hapticsEnabled by settingsRepository.hapticsEnabledFlow.collectAsStateWithLifecycle(initialValue = true)

            EMIverseTheme(
                effectsLevel = effectsLevel,
                numberFormat = numberFormat,
                hapticsEnabled = hapticsEnabled
            ) {
                var manualScreenOverride by remember { mutableStateOf<ScreenState?>(null) }
                val currentScreen = manualScreenOverride ?: when (isFirstLaunchNullable) {
                    null -> ScreenState.LOADING
                    true -> ScreenState.GET_STARTED
                    false -> ScreenState.MAIN_APP
                }

                val reduceMotion = LocalReduceMotion.current
                AnimatedContent(
                    targetState = currentScreen,
                    transitionSpec = {
                        if (reduceMotion || initialState == ScreenState.LOADING) {
                            fadeIn(animationSpec = tween(150)) togetherWith fadeOut(animationSpec = tween(150))
                        } else if (targetState == ScreenState.MAIN_APP) {
                            // Expanding reveal transition: scales up gracefully from the launch button position
                            (scaleIn(
                                initialScale = 0.92f,
                                transformOrigin = TransformOrigin(0.5f, 0.85f),
                                animationSpec = tween(380, easing = FastOutSlowInEasing)
                            ) + fadeIn(animationSpec = tween(350, easing = FastOutSlowInEasing)))
                                .togetherWith(
                                    scaleOut(
                                        targetScale = 0.95f,
                                        animationSpec = tween(300, easing = FastOutSlowInEasing)
                                    ) + fadeOut(animationSpec = tween(260, easing = FastOutSlowInEasing))
                                )
                        } else {
                            // Collapsing back transition: scales down and tucks back toward the button
                            (scaleIn(
                                initialScale = 0.95f,
                                animationSpec = tween(350, easing = FastOutSlowInEasing)
                            ) + fadeIn(animationSpec = tween(350, easing = FastOutSlowInEasing)))
                                .togetherWith(
                                    scaleOut(
                                        targetScale = 0.90f,
                                        transformOrigin = TransformOrigin(0.5f, 0.85f),
                                        animationSpec = tween(300, easing = FastOutSlowInEasing)
                                    ) + fadeOut(animationSpec = tween(240, easing = FastOutSlowInEasing))
                                )
                        }
                    },
                    label = "ScreenTransition"
                ) { screen ->
                    when (screen) {
                        ScreenState.LOADING -> {
                            // Neutral state while DataStore is read; never flashes the wrong screen
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(Color(0xFF0D092E))
                            )
                        }
                        ScreenState.GET_STARTED -> {
                            GetStartedScreen(
                                onNavigateToCalculator = {
                                    coroutineScope.launch {
                                        settingsRepository.setFirstLaunchComplete()
                                    }
                                    manualScreenOverride = ScreenState.MAIN_APP
                                }
                            )
                        }
                        ScreenState.MAIN_APP -> {
                            MainAppScaffold(
                                sharedViewModel = sharedViewModel,
                                settingsRepository = settingsRepository,
                                onNavigateToGetStarted = {
                                    manualScreenOverride = ScreenState.GET_STARTED
                                }
                            )
                        }
                    }
                }
            }
        }
    }

    /**
     * Configures the window to request the device's highest supported display refresh rate
     * (90Hz / 120Hz / 144Hz) on Android 6.0+ so the app is never locked to 60Hz.
     */
    private fun configureHighRefreshRate() {
        try {
            val modes = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                display?.supportedModes
            } else {
                @Suppress("DEPRECATION")
                windowManager.defaultDisplay?.supportedModes
            }
            val highestMode = modes?.maxByOrNull { it.refreshRate }
            if (highestMode != null && highestMode.refreshRate > 60f) {
                val layoutParams = window.attributes
                layoutParams.preferredDisplayModeId = highestMode.modeId
                window.attributes = layoutParams
            }
        } catch (_: Exception) {
            // Ignore if display mode switching is restricted by device policy
        }
    }
}
