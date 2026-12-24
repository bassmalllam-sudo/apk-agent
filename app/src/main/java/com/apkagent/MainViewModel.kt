package com.apkagent

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.apkagent.ai.AgentOrchestrator
import com.apkagent.ai.OpenAiClient
import com.apkagent.apk.AppDiscovery
import com.apkagent.apk.ApkInstaller
import com.apkagent.apk.ApkWorkspace
import com.apkagent.data.AgentLog
import com.apkagent.data.AgentRole
import com.apkagent.data.AgentState
import com.apkagent.data.AppSettings
import com.apkagent.data.MessageRole
import com.apkagent.data.ProviderConfig
import com.apkagent.data.TargetApp
import com.apkagent.data.UiMessage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

class MainViewModel(private val app: ApkAgentApp) : ViewModel() {
    private val store get() = app.settingsStore

    private val _settings = MutableStateFlow(AppSettings())
    val settings: StateFlow<AppSettings> = _settings.asStateFlow()

    private val _state = MutableStateFlow<AgentState>(AgentState.Idle)
    val state: StateFlow<AgentState> = _state.asStateFlow()

    private val _messages = MutableStateFlow<List<UiMessage>>(emptyList())
    val messages: StateFlow<List<UiMessage>> = _messages.asStateFlow()

    private val _logs = MutableStateFlow<List<AgentLog>>(emptyList())
    val logs: StateFlow<List<AgentLog>> = _logs.asStateFlow()

    private val _workspace = MutableStateFlow<ApkWorkspace?>(null)
    val workspace: StateFlow<ApkWorkspace?> = _workspace.asStateFlow()

    private val _selectedApp = MutableStateFlow<TargetApp?>(null)
    val selectedApp: StateFlow<TargetApp?> = _selectedApp.asStateFlow()

    private val _toast = MutableStateFlow<String?>(null)
    val toast: StateFlow<String?> = _toast.asStateFlow()

    private val _approvalRequest = MutableStateFlow<String?>(null)
    val approvalRequest: StateFlow<String?> = _approvalRequest.asStateFlow()
    private var approvalDeferred: kotlinx.coroutines.CompletableDeferred<Boolean>? = null

    suspend fun awaitApproval(details: String): Boolean {
        if (!settings.value.askBeforeEdit) return true
        val deferred = kotlinx.coroutines.CompletableDeferred<Boolean>()
        approvalDeferred = deferred
        _approvalRequest.value = details
        return try { deferred.await() } finally {
            approvalDeferred = null
            _approvalRequest.value = null
        }
    }

    fun respondApproval(approved: Boolean) {
        approvalDeferred?.complete(approved)
    }

    init {
        viewModelScope.launch {
            store.settings.collect { _settings.value = it }
        }
    }

    fun toast(text: String) { _toast.value = text }
    fun clearToast() { _toast.value = null }

    fun saveProvider(config: ProviderConfig) = viewModelScope.launch {
        store.saveProvider(config)
        toast("تم حفظ إعدادات المزود")
    }

    suspend fun testProvider(config: ProviderConfig): Result<String> =
        OpenAiClient(config).testConnection()

    fun setAgentColor(role: AgentRole, color: Long) = viewModelScope.launch {
        store.setAgentColor(role, color)
    }

    fun setAskBeforeEdit(value: Boolean) = viewModelScope.launch {
        store.setAskBeforeEdit(value)
    }

    fun setLimits(rounds: Int, tools: Int) = viewModelScope.launch {
        store.setLimits(rounds, tools)
    }

    fun addSkill(title: String, description: String = "") = viewModelScope.launch {
        store.addCustomSkill(title, description)
        toast("تمت إضافة المهارة")
    }

    fun deleteSkill(id: String) = viewModelScope.launch {
        store.deleteCustomSkill(id)
    }

    fun toggleSkill(id: String, enabled: Boolean) = viewModelScope.launch {
        store.toggleSkill(id, enabled)
    }

    fun installedApps(includeSystem: Boolean = false): List<TargetApp> =
        AppDiscovery.installedApps(app, includeSystem)

    fun pickTarget(target: TargetApp) = viewModelScope.launch(Dispatchers.IO) {
        _state.value = AgentState.Running(AgentRole.ASSISTANT, "تفكيك ${target.label}...")
        runCatching {
            val workspacesRoot = File(app.filesDir, "workspaces")
            val ws = ApkWorkspace.create(app, workspacesRoot, File(target.apkPath), target.label, target.packageName)
            ws.decompile().onFailure { throw it }
            _workspace.value = ws
            _selectedApp.value = target
            _messages.value = emptyList()
            _logs.value = listOf(AgentLog(AgentRole.RESEARCHER, "تم تفكيك التطبيق: ${ws.listFiles().size} ملف، و${ws.listFiles().count { it.endsWith(".smali") }} ملف smali"))
            _state.value = AgentState.Idle
        }.onFailure {
            _state.value = AgentState.Failed("تعذر تفكيك التطبيق: ${it.message}")
        }
    }

    fun pickApkUri(uri: Uri) = viewModelScope.launch(Dispatchers.IO) {
        _state.value = AgentState.Running(AgentRole.ASSISTANT, "استيراد ملف APK...")
        runCatching {
            val incoming = File(app.cacheDir, "incoming.apk")
            AppDiscovery.copyFromUri(app, uri, incoming).onFailure { throw it }
            val pm = app.packageManager
            val info = pm.getPackageArchiveInfo(incoming.absolutePath, 0)
            val appInfo = info?.applicationInfo
            appInfo?.sourceDir = incoming.absolutePath
            appInfo?.publicSourceDir = incoming.absolutePath
            val label = appInfo?.loadLabel(pm)?.toString() ?: "تطبيق مستورد"
            val pkg = info?.packageName ?: "unknown.package"
            val target = TargetApp(label, pkg, incoming.absolutePath, info?.versionName)
            _selectedApp.value = target
            val workspacesRoot = File(app.filesDir, "workspaces")
            val ws = ApkWorkspace.create(app, workspacesRoot, incoming, label, pkg)
            ws.decompile().onFailure { throw it }
            _workspace.value = ws
            _messages.value = emptyList()
            _logs.value = listOf(AgentLog(AgentRole.RESEARCHER, "تم تفكيك $label: ${ws.listFiles().size} ملف"))
            _state.value = AgentState.Idle
        }.onFailure {
            _state.value = AgentState.Failed("تعذر استيراد APK: ${it.message}")
        }
    }

    fun runAgent(prompt: String) {
        val ws = _workspace.value
        if (ws == null) {
            toast("اختر تطبيقاً أولاً")
            return
        }
        if (prompt.isBlank()) return
        val currentSettings = settings.value
        if (currentSettings.provider.apiKey.isBlank() && currentSettings.provider.baseUrl == ProviderConfig().baseUrl) {
            toast("اضبط مزود الذكاء الاصطناعي من الإعدادات أولاً")
            return
        }
        viewModelScope.launch(Dispatchers.IO) {
            _messages.value = _messages.value + UiMessage(MessageRole.USER, prompt)
            _logs.value = emptyList()
            _state.value = AgentState.Running(AgentRole.ASSISTANT, "بدء العمل...")
            runCatching {
                AgentOrchestrator(
                    settings = currentSettings,
                    workspace = ws,
                    onEvent = { log -> _logs.value = _logs.value + log },
                    onMessage = { msg -> _messages.value = _messages.value + msg },
                    onState = { st -> _state.value = st },
                    confirmEdit = { awaitApproval(it) },
                ).run(prompt)
            }.onFailure {
                val err = it.message ?: it.toString()
                _state.value = AgentState.Failed(err)
                _logs.value = _logs.value + AgentLog(AgentRole.REVIEWER, "خطأ: $err", isError = true)
                _messages.value = _messages.value + UiMessage(MessageRole.SYSTEM, "توقّف العمل: $err")
            }
        }
    }

    fun installBuiltApk() = viewModelScope.launch(Dispatchers.IO) {
        val apk = File(_workspace.value?.root ?: return@launch, "output.apk")
        if (!apk.exists()) { toast("لا يوجد APK مبني بعد"); return@launch }
        ApkInstaller.install(app, apk)
            .onSuccess { toast(it) }
            .onFailure { toast(it.message ?: "فشل التثبيت") }
    }

    fun exportBuiltApk(): Result<String> = runCatching {
        val ws = _workspace.value ?: error("لا يوجد تطبيق مختار")
        val apk = File(ws.root, "output.apk")
        require(apk.exists()) { "لا يوجد APK مبني بعد" }
        val name = "APK Agent - ${ws.info.label} - ${System.currentTimeMillis()}.apk"
        val values = ContentValues().apply {
            put(MediaStore.Downloads.DISPLAY_NAME, name)
            put(MediaStore.Downloads.MIME_TYPE, "application/vnd.android.package-archive")
            put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/APK Agent")
        }
        val uri: Uri = app.contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
            ?: error("تعذر إنشاء ملف في Downloads")
        app.contentResolver.openOutputStream(uri).use { out ->
            requireNotNull(out)
            apk.inputStream().use { input -> input.copyTo(out, 64 * 1024) }
        }
        "حُفظ في Downloads/APK Agent/$name"
    }

    fun stop() {
        _state.value = AgentState.Idle
    }

    @Suppress("UNCHECKED_CAST")
    class Factory(private val app: ApkAgentApp) : ViewModelProvider.Factory {
        override fun <T : androidx.lifecycle.ViewModel> create(modelClass: Class<T>): T =
            MainViewModel(app) as T
    }
}
