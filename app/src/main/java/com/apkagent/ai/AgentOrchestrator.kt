package com.apkagent.ai

import com.apkagent.apk.ApkWorkspace
import com.apkagent.data.AgentLog
import com.apkagent.data.AgentRole
import com.apkagent.data.AgentState
import com.apkagent.data.AppSettings
import com.apkagent.data.SkillsCatalog
import com.apkagent.data.UiMessage
import com.apkagent.data.MessageRole
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import java.io.File

class AgentOrchestrator(
    private val settings: AppSettings,
    private val workspace: ApkWorkspace,
    private val onEvent: (AgentLog) -> Unit,
    private val onMessage: (UiMessage) -> Unit,
    private val onState: (AgentState) -> Unit,
    private val confirmEdit: suspend (String) -> Boolean = { true },
) {
    private val client = OpenAiClient(settings.provider)
    private val registry = ToolRegistry(workspace)
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }
    private val skills = SkillsCatalog.BUILT_IN.filter { it.id in settings.enabledSkills } + settings.customSkills

    private var totalToolCalls = 0

    suspend fun run(userRequest: String) {
        totalToolCalls = 0
        require(settings.provider.apiKey.isNotBlank() || settings.provider.baseUrl.isNotBlank()) {
            "أضِط مزود الذكاء الاصطناعي من الإعدادات أولاً"
        }
        require(settings.provider.model.isNotBlank()) { "اسم الموديل فارغ" }

        // 1. Assistant understands & plans
        setStage(AgentRole.ASSISTANT, "فهم الطلب وتوزيع الشغل")
        val plan = ask(
            AgentRole.ASSISTANT,
            "طلب المستخدم:\n$userRequest\n\nالتطبيق الحالي: ${workspace.info.label} (${workspace.info.packageName})\n" +
                "اكتب خطة تنفيذ مختصرة بالعربية: ماذا يفحص الباحث، وماذا يعدّل المبرمج، وماذا يراجع المراجع.",
        )

        // 2. Researcher inspects the APK (read-only)
        setStage(AgentRole.RESEARCHER, "فحص التطبيق واستخراج المعلومات")
        val findings = askWithTools(
            AgentRole.RESEARCHER,
            "طلب المستخدم:\n$userRequest\n\nخطة المساعد:\n$plan\n\n" +
                "افحص التطبيق جيداً باستخدام الأدوات، وأرجع تقريراً بالمسارات والأسطر والكلاسات الدقيقة المرتبطة بالطلب.",
        )

        // 3+4. Programmer edits & builds, Reviewer checks; repeat until approved (no hard cap)
        var reviewerNotes = ""
        var programmerReport = ""
        var reviewRound = 0
        while (true) {
            reviewRound++
            if (settings.maxAgentRounds > 0 && reviewRound > settings.maxAgentRounds) {
                throw IllegalStateException("تم الوصول للحد المضبوط لجولات المراجعة (${settings.maxAgentRounds})")
            }
            if (!confirmEdit("تطبيق التعديلات على ${workspace.info.label} وبناء APK")) {
                onState(AgentState.Idle)
                onMessage(UiMessage(MessageRole.SYSTEM, "تم إلغاء التعديل بناءً على اختيارك."))
                return
            }
            setStage(AgentRole.PROGRAMMER, "تطبيق التعديلات والبناء (جولة $reviewRound)")
            programmerReport = askWithTools(
                AgentRole.PROGRAMMER,
                buildString {
                    appendLine("طلب المستخدم:\n$userRequest")
                    appendLine("\nتقرير الباحث:\n$findings")
                    if (reviewerNotes.isNotBlank()) appendLine("\nملاحظات المراجع من الجولة السابقة — أصلحها بالكامل:\n$reviewerNotes")
                    appendLine("\nنفّذ التعديلات المطلوبة بالأدوات، ثم استدعِ build_apk للتأكد من نجاح التجميع والتوقيع.")
                    appendLine("لا تسأل المستخدم، ولا تتوقف حتى ينجح البناء.")
                },
            )

            setStage(AgentRole.REVIEWER, "مراجعة التعديلات قبل التسليم (جولة $reviewRound)")
            reviewerNotes = askWithTools(
                AgentRole.REVIEWER,
                buildString {
                    appendLine("طلب المستخدم:\n$userRequest")
                    appendLine("\nتقرير الباحث:\n$findings")
                    appendLine("\nتقرير المبرمج:\n$programmerReport")
                    appendLine("\nالتعديلات الحالية (get_diff):")
                    appendLine(registry.execute("get_diff", JsonObject(emptyMap())))
                    appendLine("\nراجع كل شيء. ابدأ ردك بكلمة «موافق» إذا كان كل شيء سليماً والـ APK مبني، أو «يحتاج إصلاح» مع ذكر الأخطاء بدقة.")
                },
            )
            if (approved(reviewerNotes)) break
        }

        val built = File(workspace.root, "output.apk").takeIf { it.exists() }
        // 5. Assistant final summary to user
        setStage(AgentRole.ASSISTANT, "تلخيص النتيجة")
        val summary = ask(
            AgentRole.ASSISTANT,
            "طلب المستخدم كان: $userRequest\n\nتقرير المبرمج:\n$programmerReport\n\nقرار المراجع:\n$reviewerNotes\n\n" +
                "اكتب رداً نهائياً مختصراً وودوداً بالعربية يوضح ما تم تعديله، وهل تم بناء APK وتوقيعه، ومسار الملف إن وُجد.",
        )
        onMessage(UiMessage(MessageRole.AGENT, summary, AgentRole.ASSISTANT))
        onState(AgentState.Done(summary, built?.absolutePath))
    }

    private fun approved(review: String): Boolean {
        val head = review.trim().lineSequence().firstOrNull().orEmpty()
        if (head.contains("يحتاج إصلاح") || head.contains("فشل") || head.contains("خطأ")) return false
        if (head.contains("موافق") || head.contains("سليم") || head.contains("نجح")) return true
        return !review.contains("يحتاج إصلاح", ignoreCase = true) &&
            !review.contains("فشل البناء", ignoreCase = true)
    }

    private fun setStage(role: AgentRole, task: String) {
        onState(AgentState.Running(role, task))
        onEvent(AgentLog(role, task))
    }

    private suspend fun ask(role: AgentRole, task: String): String {
        val res = client.complete(
            listOf(
                LlmMessage("system", AgentPrompts.systemPrompt(role, skills)),
                LlmMessage("user", task),
            ),
            tools = emptyList(),
        )
        return res.content ?: "لم يُرجع الموديل رداً نصياً"
    }

    private suspend fun askWithTools(role: AgentRole, task: String): String {
        val tools = registry.toolsFor(role)
        val messages = mutableListOf(
            LlmMessage("system", AgentPrompts.systemPrompt(role, skills)),
            LlmMessage("user", task),
        )
        var toolRounds = 0
        while (true) {
            val res = client.complete(messages, tools)
            messages.add(LlmMessage("assistant", res.content, res.toolCalls.ifEmpty { null }))
            if (res.toolCalls.isEmpty()) {
                return res.content ?: "اكتمل العمل دون رد نصي"
            }
            for (call in res.toolCalls) {
                totalToolCalls++
                if (settings.maxToolCalls > 0 && totalToolCalls > settings.maxToolCalls) {
                    throw IllegalStateException("تم الوصول للحد المضبوط لاستدعاءات الأدوات (${settings.maxToolCalls})")
                }
                val args = runCatching { json.parseToJsonElement(call.arguments) as? JsonObject }.getOrNull()
                    ?: JsonObject(emptyMap())
                val output = runCatching { registry.execute(call.name, args) }
                    .getOrElse { "خطأ في الأداة ${call.name}: ${it.message}" }
                onEvent(AgentLog(role, "${call.name}: ${output.take(160).replace('\n', ' ')}", tool = call.name,
                    isError = output.startsWith("خطأ") || output.startsWith("فشل")))
                messages.add(LlmMessage("tool", output, toolCallId = call.id, name = call.name))
            }
            toolRounds++
            if (tools.isEmpty()) return res.content.orEmpty()
        }
    }
}
