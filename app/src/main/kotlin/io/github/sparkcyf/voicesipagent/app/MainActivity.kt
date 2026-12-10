package io.github.sparkcyf.voicesipagent.app

import android.os.Bundle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue

class MainActivity : DialerRoleActivity() {
    private var serviceInstalled by mutableStateOf(false)

    override fun onResume() {
        super.onResume()
        serviceInstalled = isAccessServiceInstalled(this)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val runtime = GatewayRuntime.get(this)
        GatewayService.start(this)
        setContent {
            GatewayTheme {
                val message by roleMessage.collectAsState()
                var page by rememberSaveable { mutableStateOf(GatewayPage.Console) }
                var tab by rememberSaveable { mutableStateOf(PbxTab.Overview) }
                var setupOrigin by rememberSaveable { mutableStateOf(GatewayPage.Console) }
                val openSetup = {
                    serviceInstalled = isAccessServiceInstalled(this)
                    setupOrigin = page
                    page = GatewayPage.Setup
                }
                val back = {
                    when (page) {
                        GatewayPage.About -> page = GatewayPage.Settings
                        GatewayPage.Setup -> page = setupOrigin
                        GatewayPage.Settings -> page = GatewayPage.Console
                        GatewayPage.Console -> tab = PbxTab.Overview
                    }
                }
                BackHandler(enabled = page != GatewayPage.Console || tab != PbxTab.Overview, onBack = back)
                when (page) {
                    GatewayPage.Console -> ModernScreen(runtime, tab, { tab = it }, ::setTakeoverFromUi, openSetup) {
                        page = GatewayPage.Settings
                    }
                    GatewayPage.Settings -> GatewaySettingsScreen(
                        runtime, message, back, { page = GatewayPage.About },
                        ::requestDialer, ::switchDialer, ::chooseDialerInSettings, ::cancelDialerChange,
                        requestPhoneAccess = ::requestPhoneAccess, requestNotificationAccess = ::requestNotificationAccess,
                        openSetup = openSetup,
                    )
                    GatewayPage.Setup -> GatewaySetupScreen(
                        runtime, serviceInstalled, back, ::requestPhoneAccess, { setTakeoverFromUi(true) }, ::requestDialer,
                        openSettings = { page = GatewayPage.Settings },
                        openExtensions = { tab = PbxTab.Extensions; page = GatewayPage.Console },
                    )
                    GatewayPage.About -> GatewayAboutScreen(back)
                }
            }
        }
    }
}

private enum class GatewayPage { Console, Settings, Setup, About }
