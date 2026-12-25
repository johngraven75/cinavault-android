package com.cinavault.android

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.cinavault.android.data.AppDestination
import com.cinavault.android.ui.CinaVaultApp
import com.cinavault.android.ui.CinaVaultRecoveryHost
import com.cinavault.android.ui.detectPreviousAbnormalExit
import com.cinavault.android.ui.theme.CinaVaultTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        // Review F10: the exit-reason lookup is a binder IPC call. It runs off
        // the main thread; the UI is composed once its result is known.
        lifecycleScope.launch(Dispatchers.Default) {
            val initialRecoveryDiagnostic = detectPreviousAbnormalExit(this@MainActivity)
            withContext(Dispatchers.Main) {
                setContent {
                    val viewModel: CinaVaultViewModel = viewModel()
                    val state by viewModel.state.collectAsStateWithLifecycle()
                    CinaVaultTheme {
                        CinaVaultRecoveryHost(
                            initialDiagnostic = initialRecoveryDiagnostic,
                            onRecoverToLibrary = {
                                viewModel.clearError()
                                viewModel.navigate(AppDestination.Library)
                            },
                        ) {
                            CinaVaultApp(
                                state = state,
                                onPasswordLogin = viewModel::loginWithPassword,
                                onAccessKeyLogin = viewModel::loginWithAccessKey,
                                onLogout = viewModel::logout,
                                onNavigate = viewModel::navigate,
                                onSearch = viewModel::setSearchQuery,
                                onOpenMedia = viewModel::openMedia,
                                onRefresh = viewModel::refreshLibrary,
                                onControlAction = viewModel::runControlAction,
                                onToggleAutopilot = viewModel::toggleAutopilot,
                                onRunAutopilot = viewModel::runAutopilotNow,
                                onDismissError = viewModel::clearError,
                                onSendAgentMessage = viewModel::sendAgentMessage,
                                onResetAgent = viewModel::resetAgentConversation,
                                absoluteMediaUrl = viewModel::absoluteMediaUrl,
                                sessionToken = viewModel::sessionToken,
                            )
                        }
                    }
                }
            }
        }
    }
}
