package com.coneale.tasks.ui.activities

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation3.runtime.NavKey
import com.coneale.tasks.logic.SettingsRepository
import com.coneale.tasks.ui.navigation.TopLevelBackStack
import com.coneale.tasks.ui.navigation.VerveDoDestinations
import com.coneale.tasks.ui.navigation.VerveDoScreen
import com.coneale.tasks.ui.pages.settings.SettingsAppearanceUiState
import com.coneale.tasks.utils.ConfettiController
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.runBlocking
import timber.log.Timber
import java.io.IOException

class MainViewModel(
    private val settingsRepository: SettingsRepository,
    private val confettiController: ConfettiController
) : ViewModel() {
    val timber = Timber.tag("MainViewModel")

    val startDestination = runBlocking {
        settingsRepository.startupPage
            .map {
                when (it) {
                    VerveDoDestinations.Overview -> VerveDoScreen.Overview
                    VerveDoDestinations.Tasks -> VerveDoScreen.Tasks
                    VerveDoDestinations.Settings -> VerveDoScreen.Settings.Main
                }
            }
            .catch { e ->
                if (e !is IOException) throw e
                timber.e(e, "Failed to get startup page, fallback to overview page.")
                emit(VerveDoScreen.Overview)
            }
            .firstOrNull() ?: VerveDoScreen.Overview
    }

    val backStack = TopLevelBackStack<NavKey>(startDestination)

    val isConfettiVisible = confettiController.visible
    val secureModeFlow = settingsRepository.secureModeFlow
    val hapticFeedbackFlow = settingsRepository.hapticFeedbackFlow
    val appearanceUiState: StateFlow<SettingsAppearanceUiState> = combine(
        settingsRepository.dynamicColorFlow,
        settingsRepository.paletteStyleFlow,
        settingsRepository.darkModeFlow,
        settingsRepository.pureBlackFlow,
        settingsRepository.contrastLevelFlow
    ) { dynamicColor, paletteStyle, darkMode, pureBlackMode, contrastLevel ->
        SettingsAppearanceUiState(
            dynamicColor = dynamicColor,
            paletteStyle = paletteStyle,
            darkMode = darkMode,
            pureBlackMode = pureBlackMode,
            contrastLevel = contrastLevel
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = SettingsAppearanceUiState()
    )

    fun setConfettiVisibility(visible: Boolean) = confettiController.setVisibility(visible)
}