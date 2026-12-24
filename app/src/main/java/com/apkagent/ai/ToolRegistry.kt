package com.apkagent.ai

import com.apkagent.apk.ApkWorkspace
import com.apkagent.apk.ApkInstaller
import com.apkagent.data.AgentRole
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonPrimitive

class ToolRegistry(private val workspace: ApkWorkspace) {
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    private val pPath = ToolSpec.ToolParam("string", "المسار النسبي داخل التطبيق المفكك، مثل smali/com/example/MainActivity.smali أو AndroidManifest.xml")
    private val pQuery = ToolSpec.ToolParam("string", "النص أو الكلمة المطلوب البحث عنها")
    private val pPrefix = ToolSpec.ToolParam("string", "بادئة المسار لتصفية النتائج (اختياري)")

    private val readTools = listOf(
        ToolSpec("list_files", "عرض قائمة الملفات في التطبيق المفكك (smali, AndroidManifest.xml, res, assets...)",
            mapOf("prefix" to pPrefix, "limit" to ToolSpec.ToolParam("integer", "أقصى عدد ملفات")),
            listOf("prefix")),
        ToolSpec("read_file", "قراءة محتوى ملف نصي أو smali أو AndroidManifest.xml",
            mapOf("path" to pPath), listOf("path")),
        ToolSpec("search_text", "البحث عن نص داخل كل ملفات التطبيق المفككة وإرجاع المسار ورقم السطر",
            mapOf("query" to pQuery, "prefix" to pPrefix), listOf("query")),
        ToolSpec("get_manifest", "قراءة AndroidManifest.xml كاملاً بصيغة XML مقروءة", emptyMap()),
        ToolSpec("get_app_summary", "ملخص التطبيق: الحزمة، الإذنات، الأنشطة، عدد ملفات smali والموارد", emptyMap()),
        ToolSpec("get_diff", "عرض قائمة التعديلات التي أُجريت على التطبيق حتى الآن", emptyMap()),
    )

    private val writeTools = listOf(
        ToolSpec("write_file", "كتابة أو تعديل ملف في التطبيق المفكك (smali / manifest / resources / assets). يُنشئ الملف إذا لم يكن موجوداً",
            mapOf("path" to pPath, "content" to ToolSpec.ToolParam("string", "المحتوى الكامل الجديد للملف")),
            listOf("path", "content")),
        ToolSpec("delete_file", "حذف ملف من التطبيق المفكك",
            mapOf("path" to pPath), listOf("path")),
        ToolSpec("build_apk", "تجميع كل ملفات smali وإعادة بناء AndroidManifest.xml ومحاذاة وتوقيع APK نهائي. يُرجع مسار APK أو رسالة الخطأ بالتفصيل", emptyMap()),
        ToolSpec("install_apk", "تثبيت آخر APK مبني على الهاتف", emptyMap()),
    )

    fun toolsFor(role: AgentRole): List<ToolSpec> = when (role) {
        AgentRole.ASSISTANT -> emptyList()
        AgentRole.RESEARCHER -> readTools
        AgentRole.REVIEWER -> readTools
        AgentRole.PROGRAMMER -> readTools + writeTools
    }

    fun execute(name: String, args: JsonObject): String {
        fun str(key: String, default: String = ""): String =
            args[key]?.jsonPrimitive?.content ?: default
        return when (name) {
            "list_files" -> {
                val prefix = str("prefix")
                val limit = args["limit"]?.jsonPrimitive?.content?.toIntOrNull()?.coerceIn(1, 5000) ?: 400
                val files = workspace.listFiles(20_000)
                    .filter { prefix.isEmpty() || it.startsWith(prefix) }
                if (files.isEmpty()) "لا توجد ملفات${if (prefix.isNotEmpty()) " تطابق $prefix" else ""}"
                else "إجمالي ${files.size} ملف، أول $limit:\n" + files.take(limit).joinToString("\n")
            }
            "read_file" -> workspace.readFile(str("path"))
                ?: "الملف غير موجود: ${str("path")}"
            "search_text" -> {
                val hits = workspace.searchText(str("query"), str("prefix"))
                if (hits.isEmpty()) "لا توجد نتائج" else hits.joinToString("\n")
            }
            "get_manifest" -> workspace.readFile("AndroidManifest.xml") ?: "المانيفست غير موجود"
            "get_app_summary" -> {
                val files = workspace.listFiles(20_000)
                val smali = files.count { it.startsWith("smali") && it.endsWith(".smali") }
                val manifest = workspace.readFile("AndroidManifest.xml").orEmpty()
                val permissions = Regex("android:name=\"(android\\.permission\\.[^\"]+)\"")
                    .findAll(manifest).map { it.groupValues[1] }.distinct().toList()
                val activities = Regex("<activity\\b[^>]*android:name=\"([^\"]+)\"")
                    .findAll(manifest).map { it.groupValues[1] }.toList()
                buildString {
                    appendLine("الحزمة: ${workspace.info.packageName}")
                    appendLine("الاسم: ${workspace.info.label}")
                    appendLine("إجمالي الملفات: ${files.size}")
                    appendLine("ملفات smali: $smali")
                    appendLine("الأذونات (${permissions.size}): ${permissions.take(60).joinToString(", ")}")
                    appendLine("الأنشطة (${activities.size}): ${activities.take(40).joinToString(", ")}")
                    appendLine("أهم المجلدات: " + files.map { it.substringBefore('/') }.distinct().take(25).joinToString(", "))
                }
            }
            "get_diff" -> {
                val diff = workspace.diff()
                if (diff.isEmpty()) "لا توجد تعديلات بعد" else diff.take(400).joinToString("\n")
            }
            "write_file" -> workspace.writeFile(str("path"), str("content"))
                .fold(onSuccess = { "تمت كتابة $it بنجاح" }, onFailure = { "خطأ في الكتابة: ${it.message}" })
            "delete_file" -> workspace.deleteFile(str("path"))
                .fold(onSuccess = { "تم حذف $it" }, onFailure = { "خطأ في الحذف: ${it.message}" })
            "build_apk" -> workspace.rebuild()
                .fold(
                    onSuccess = { "تم البناء والتوقيع بنجاح: ${it.absolutePath} (${it.length()} bytes)" },
                    onFailure = { "فشل البناء: ${it.message}\n${it.stackTraceToString().lineSequence().take(8).joinToString("\n")}" },
                )
            "install_apk" -> {
                val built = java.io.File(workspace.root, "output.apk")
                if (!built.exists()) "لا يوجد APK مبني بعد، استدعِ build_apk أولاً"
                else ApkInstaller.install(workspace.info.let { com.apkagent.ApkAgentApp.instance }, built)
                    .fold(onSuccess = { it }, onFailure = { "فشل التثبيت: ${it.message}" })
            }
            else -> "أداة غير معروفة: $name"
        }
    }
}
