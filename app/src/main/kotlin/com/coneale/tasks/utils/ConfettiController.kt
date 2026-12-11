package com.coneale.tasks.utils

import androidx.compose.runtime.mutableStateOf

class ConfettiController {
    val visible = mutableStateOf(false)

    fun setVisibility(show: Boolean) {
        visible.value = show
    }
}