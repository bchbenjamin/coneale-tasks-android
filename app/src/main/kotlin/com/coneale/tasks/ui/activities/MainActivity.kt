package com.coneale.tasks.ui.activities

import android.os.Bundle
import android.content.Intent
import com.coneale.tasks.cloud.WorkspaceActivity
import com.coneale.tasks.R
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteScaffold
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteScaffoldValue
import androidx.compose.material3.adaptive.navigationsuite.rememberNavigationSuiteScaffoldState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.glance.appwidget.updateAll
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import com.coneale.tasks.constants.Constants
import com.coneale.tasks.ui.VerveDoDefaults
import com.coneale.tasks.ui.components.ActivityConfigure
import com.coneale.tasks.ui.components.Confetti
import com.coneale.tasks.ui.navigation.TopNavigation
import com.coneale.tasks.ui.navigation.VerveDoDestinations
import com.coneale.tasks.ui.theme.VerveDoTheme
import com.coneale.tasks.ui.widget.all.AllIncompleteWidget
import com.coneale.tasks.ui.widget.today.TodayTaskWidget
import com.coneale.tasks.utils.VibrationUtils
import com.coneale.tasks.utils.configureEdgeToEdge
import com.coneale.tasks.utils.isDark
import kotlinx.coroutines.launch
import org.koin.compose.viewmodel.koinViewModel

class MainActivity : ComponentActivity() {
    val allIncompleteWidget = AllIncompleteWidget()
    val todayTaskWidget = TodayTaskWidget()

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        configureEdgeToEdge()
        super.onCreate(savedInstanceState)

        setContent {
            val viewModel: MainViewModel = koinViewModel()
            val appearanceUiState by viewModel.appearanceUiState.collectAsStateWithLifecycle()
            val secureMode by viewModel.secureModeFlow.collectAsStateWithLifecycle(Constants.PREF_SECURE_MODE_DEFAULT)
            val hapticFeedback by viewModel.hapticFeedbackFlow.collectAsStateWithLifecycle(
                initialValue = Constants.PREF_HAPTIC_FEEDBACK_DEFAULT
            )
            val isConfettiVisible by viewModel.isConfettiVisible
            val navigationScaffoldState = rememberNavigationSuiteScaffoldState()

            val topBackStack = viewModel.backStack

            ActivityConfigure(
                window = window,
                darkMode = appearanceUiState.darkMode,
                secureMode = secureMode,
                hapticFeedback = hapticFeedback
            )

            // 当BackStack出现非顶层路由时，隐藏底部导航栏
            LaunchedEffect(topBackStack.backStack.lastOrNull()) {
                val isTopLevel =
                    topBackStack.backStack.lastOrNull() in VerveDoDestinations.entries.map { it.route }
                if (isTopLevel) {
                    if (navigationScaffoldState.currentValue != NavigationSuiteScaffoldValue.Visible) navigationScaffoldState.show()
                } else {
                    if (navigationScaffoldState.currentValue != NavigationSuiteScaffoldValue.Hidden) navigationScaffoldState.hide()
                }
            }

            VerveDoTheme(
                darkTheme = appearanceUiState.darkMode.isDark(),
                pureBlackMode = appearanceUiState.pureBlackMode,
                style = appearanceUiState.paletteStyle,
                contrastLevel = appearanceUiState.contrastLevel,
                dynamicColor = appearanceUiState.dynamicColor
            ) {
                Surface(
                    color = VerveDoDefaults.Colors.Background,
                    modifier = Modifier.fillMaxSize()
                ) {
                    val view = LocalView.current

                    NavigationSuiteScaffold(
                        state = navigationScaffoldState,
                        navigationSuiteItems = {
                            item(
                                icon = { Icon(painterResource(R.drawable.ic_dns), contentDescription = null) },
                                label = { Text("Coneale") },
                                selected = false,
                                onClick = { startActivity(Intent(this@MainActivity, WorkspaceActivity::class.java)) }
                            )
                            VerveDoDestinations.entries.forEach { destination ->
                                val selected = destination.route == topBackStack.topLevelKey
                                item(
                                    icon = {
                                        Crossfade(selected) {
                                            if (it) {
                                                Icon(
                                                    painter = painterResource(destination.selectedIcon),
                                                    contentDescription = null
                                                )
                                            } else {
                                                Icon(
                                                    painter = painterResource(destination.icon),
                                                    contentDescription = null
                                                )
                                            }
                                        }
                                    },
                                    label = { Text(stringResource(destination.label)) },
                                    selected = selected,
                                    onClick = {
                                        VibrationUtils.performHapticFeedback(view)
                                        topBackStack.addTopLevel(destination.route)
                                    }
                                )
                            }
                        },
                        containerColor = VerveDoDefaults.Colors.Background,
                        modifier = Modifier.fillMaxSize()
                    ) {
                        TopNavigation(
                            backStack = topBackStack,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                    Confetti(
                        visible = isConfettiVisible,
                        onVisibilityChange = { viewModel.setConfettiVisibility(it) },
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }
        }
    }

    override fun onStop() {
        super.onStop()
        lifecycleScope.launch {
            // TODO: 更新逻辑还需优化，最好是在update方法里执行
            allIncompleteWidget.updateAll(applicationContext)
            todayTaskWidget.updateAll(applicationContext)
        }
    }
}
