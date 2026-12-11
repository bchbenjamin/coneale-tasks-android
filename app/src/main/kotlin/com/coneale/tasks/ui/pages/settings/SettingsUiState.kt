package com.coneale.tasks.ui.pages.settings

import com.coneale.tasks.constants.Constants
import com.coneale.tasks.logic.model.ContrastLevel
import com.coneale.tasks.logic.model.DarkMode
import com.coneale.tasks.logic.model.PaletteStyle
import com.coneale.tasks.ui.navigation.VerveDoDestinations

data class SettingsAppearanceUiState(
    val dynamicColor: Boolean = Constants.PREF_DYNAMIC_COLOR_DEFAULT,
    val paletteStyle: PaletteStyle = PaletteStyle.TonalSpot,
    val darkMode: DarkMode = DarkMode.FollowSystem,
    val pureBlackMode: Boolean = Constants.PREF_PURE_BLACK_MODE_DEFAULT,
    val contrastLevel: ContrastLevel = ContrastLevel.Default
)

data class SettingsInterfaceUiState(
    val startupPage: VerveDoDestinations = VerveDoDestinations.Overview,
    val textFieldAutoFocus: Boolean = Constants.PREF_TEXT_FIELD_AUTO_FOCUS_DEFAULT,
    val secureMode: Boolean = Constants.PREF_SECURE_MODE_DEFAULT,
    val hapticFeedback: Boolean = Constants.PREF_HAPTIC_FEEDBACK_DEFAULT,
    val showDialog: Boolean = false
)

data class SettingsDataUiState(
    // val showBackupFormatDialog: Boolean = false,
    val showRestoreDialog: Boolean = false
)

data class SettingsDataCategoryUiState(
    val categories: List<String> = emptyList(),
    val editingCategory: String = "",
    val showAddDialog: Boolean = false
)
