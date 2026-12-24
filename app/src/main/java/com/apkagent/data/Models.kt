package com.apkagent.data

import kotlinx.serialization.Serializable

enum class AgentRole(
    val arabicName: String,
    val colorName: String,
    val defaultColor: Long,
    val description: String,
) {
    ASSISTANT(
        "المساعد",
        "أخضر",
        0xFF12A87A,
        "يتكلم معك، يفهم طلبك، ويوزّع الشغل",
    ),
    RESEARCHER(
        "الباحث",
        "أزرق",
        0xFF2E8BE8,
        "يفتّش في التطبيق ويعرف كل شيء بيحصل فين",
    ),
    REVIEWER(
        "المراجع",
        "بنفسجي",
        0xFF8B5CF6,
        "يراجع الشغل ويمسك الأخطاء قبل البناء",
    ),
    PROGRAMMER(
        "المبرمج",
        "برتقالي",
        0xFFF59E38,
        "يكتب التعديلات ويصلح الأخطاء ويبني APK",
    );
}

val PALETTE = listOf(
    0xFF4CB944, // green
    0xFFEAB308, // yellow
    0xFFEF4444, // red
    0xFF8B5CF6, // purple
    0xFFF97316, // orange
    0xFF2E8BE8, // blue
    0xFF12A87A, // teal
)

@Serializable
data class ProviderConfig(
    val baseUrl: String = "https://www.freeai.com/api/v1",
    val apiKey: String = "",
    val model: String = "auto/coding:free",
    val enabled: Boolean = true,
)

@Serializable
data class Skill(
    val id: String,
    val title: String,
    val description: String = "",
    val builtIn: Boolean = true,
)

data class AppSettings(
    val provider: ProviderConfig = ProviderConfig(),
    val agentColors: Map<AgentRole, Long> = AgentRole.entries.associateWith { it.defaultColor },
    val askBeforeEdit: Boolean = false, // full auto by default, as requested
    val maxAgentRounds: Int = 0, // 0 = unlimited
    val maxToolCalls: Int = 0, // 0 = unlimited
    val enabledSkills: Set<String> = emptySet(),
    val customSkills: List<Skill> = emptyList(),
)

data class TargetApp(
    val label: String,
    val packageName: String,
    val apkPath: String,
    val versionName: String? = null,
    val isSystem: Boolean = false,
)

data class WorkspaceInfo(
    val id: String,
    val label: String,
    val packageName: String,
    val rootDir: String,
    val sourceApk: String,
    val decompiled: Boolean = false,
    val lastBuiltApk: String? = null,
)

data class AgentLog(
    val agent: AgentRole,
    val message: String,
    val tool: String? = null,
    val isError: Boolean = false,
    val timestamp: Long = System.currentTimeMillis(),
)

data class UiMessage(
    val role: MessageRole,
    val text: String,
    val agent: AgentRole? = null,
    val timestamp: Long = System.currentTimeMillis(),
)

enum class MessageRole { USER, AGENT, SYSTEM }

sealed interface AgentState {
    data object Idle : AgentState
    data class Running(val agent: AgentRole, val task: String) : AgentState
    data class Done(val summary: String, val apkPath: String?) : AgentState
    data class Failed(val error: String) : AgentState
}
