package com.coneale.tasks.ui.components

import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.coneale.tasks.ui.VerveDoDefaults

@Composable
fun RoundedScreenContainer(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    Surface(
        modifier = modifier.padding(horizontal = VerveDoDefaults.screenHorizontalPadding),
        color = VerveDoDefaults.Colors.Background,
        shape = VerveDoDefaults.ScreenContainerShape,
        content = content
    )
}