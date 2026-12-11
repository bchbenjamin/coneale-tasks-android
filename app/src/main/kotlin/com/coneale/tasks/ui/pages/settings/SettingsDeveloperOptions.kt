package com.coneale.tasks.ui.pages.settings

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.coneale.tasks.R
import com.coneale.tasks.ui.components.TopAppBarScaffold
import com.coneale.tasks.ui.pages.settings.components.SettingsContainer
import com.coneale.tasks.ui.pages.settings.components.SettingsItem

@Composable
fun SettingsDeveloperOptions(
    toPaddingPage: () -> Unit,
    onNavigateUp: () -> Unit,
    modifier: Modifier = Modifier
) {
    TopAppBarScaffold(
        title = stringResource(R.string.pref_developer_options),
        onBack = onNavigateUp,
        modifier = modifier,
    ) {
        SettingsContainer(Modifier.fillMaxSize()) {
            item(key = 1) {
                SettingsItem(
                    leadingIconRes = R.drawable.ic_padding,
                    title = stringResource(R.string.pref_padding),
                    onClick = toPaddingPage
                )
            }
        }
    }
}