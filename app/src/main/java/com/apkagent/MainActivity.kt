package com.apkagent

import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.apkagent.data.SkillsCatalog
import com.apkagent.ui.screens.AppPickerScreen
import com.apkagent.ui.screens.ChatScreen
import com.apkagent.ui.screens.CodeScreen
import com.apkagent.ui.screens.HomeScreen
import com.apkagent.ui.screens.ProviderScreen
import com.apkagent.ui.screens.SkillsScreen
import com.apkagent.ui.screens.TeamIdentityScreen
import com.apkagent.ui.theme.ApkAgentTheme

private sealed interface Screen {
    data object Home : Screen
    data object Provider : Screen
    data object AppPicker : Screen
    data object Chat : Screen
    data object Team : Screen
    data object Skills : Screen
    data object Code : Screen
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            val vm: MainViewModel = viewModel(factory = MainViewModel.Factory(application as ApkAgentApp))
            val settings by vm.settings.collectAsStateWithLifecycle()
            val state by vm.state.collectAsStateWithLifecycle()
            val messages by vm.messages.collectAsStateWithLifecycle()
            val logs by vm.logs.collectAsStateWithLifecycle()
            val workspace by vm.workspace.collectAsStateWithLifecycle()
            val selectedApp by vm.selectedApp.collectAsStateWithLifecycle()
            val toast by vm.toast.collectAsStateWithLifecycle()
            val approval by vm.approvalRequest.collectAsStateWithLifecycle()

            var stack by remember { mutableStateOf(listOf<Screen>(Screen.Home)) }
            val current = stack.last()
            fun go(screen: Screen) { stack = stack + screen }
            fun back() { if (stack.size > 1) stack = stack.dropLast(1) }

            val apkPicker = rememberLauncherForActivityResult(
                ActivityResultContracts.OpenDocument()
            ) { uri ->
                if (uri != null) {
                    vm.pickApkUri(uri)
                    stack = listOf(Screen.AppPicker)
                }
            }

            LaunchedEffect(toast) {
                if (toast != null) {
                    Toast.makeText(this@MainActivity, toast, Toast.LENGTH_LONG).show()
                    vm.clearToast()
                }
            }

            ApkAgentTheme(settings) {
                when (current) {
                    Screen.Home -> HomeScreen(
                        selectedApp = selectedApp,
                        onPickApp = { go(Screen.AppPicker) },
                        onOpenChat = { go(Screen.Chat) },
                        onProvider = { go(Screen.Provider) },
                        onTeam = { go(Screen.Team) },
                        onSkills = { go(Screen.Skills) },
                    )
                    Screen.Provider -> ProviderScreen(
                        config = settings.provider,
                        onBack = ::back,
                        onSave = vm::saveProvider,
                        onTest = { vm.testProvider(it) },
                        onToast = vm::toast,
                    )
                    Screen.AppPicker -> AppPickerScreen(
                        apps = remember { vm.installedApps() },
                        onBack = ::back,
                        onPick = {
                            vm.pickTarget(it)
                            go(Screen.Chat)
                        },
                        onImportApk = { apkPicker.launch(arrayOf("application/vnd.android.package-archive", "*/*")) },
                    )
                    Screen.Chat -> ChatScreen(
                        app = selectedApp,
                        state = state,
                        messages = messages,
                        logs = logs,
                        askBeforeEdit = settings.askBeforeEdit,
                        approvalRequest = approval,
                        builtApkPath = workspace?.root?.let { "$it/output.apk" }?.takeIf { java.io.File(it).exists() },
                        onBack = ::back,
                        onCode = { go(Screen.Code) },
                        onSend = vm::runAgent,
                        onToggleAsk = vm::setAskBeforeEdit,
                        onApprove = vm::respondApproval,
                        onInstall = vm::installBuiltApk,
                        onExport = { vm.exportBuiltApk().onSuccess(vm::toast).onFailure { vm.toast(it.message ?: "فشل التصدير") } },
                        onStop = vm::stop,
                    )
                    Screen.Team -> TeamIdentityScreen(
                        colors = settings.agentColors,
                        onBack = ::back,
                        onColor = vm::setAgentColor,
                    )
                    Screen.Skills -> SkillsScreen(
                        skills = SkillsCatalog.BUILT_IN + settings.customSkills,
                        onBack = ::back,
                        onCustomize = { go(Screen.Team) },
                        onAddSkill = vm::addSkill,
                        onDeleteSkill = vm::deleteSkill,
                    )
                    Screen.Code -> CodeScreen(
                        workspace = workspace,
                        onBack = ::back,
                        onToast = vm::toast,
                    )
                }
            }
        }
    }
}
