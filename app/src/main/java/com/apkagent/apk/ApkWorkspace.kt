package com.apkagent.apk

import android.content.Context
import com.apkagent.data.WorkspaceInfo
import java.io.File
import java.util.zip.ZipFile

/** A decompiled, editable APK workspace living in app-private storage. */
class ApkWorkspace(
    val info: WorkspaceInfo,
    val root: File,
    private val context: Context,
) {
    val fs: File get() = File(root, "fs")
    val originalApk: File get() = File(root, "original.apk")

    private val signatureSuffixes = listOf(".SF", ".RSA", ".DSA", ".EC")
    private val binaryExtensions = setOf("png", "jpg", "jpeg", "webp", "gif", "so", "arsc", "dex", "ttf", "otf", "ogg", "mp3", "mp4", "zip", "jar")

    companion object {
        fun create(context: Context, workspacesRoot: File, sourceApk: File, label: String, packageName: String): ApkWorkspace {
            val id = "ws_" + System.currentTimeMillis().toString(36)
            val root = File(workspacesRoot, id)
            root.mkdirs()
            sourceApk.copyTo(File(root, "original.apk"), overwrite = true)
            val info = WorkspaceInfo(id, label, packageName, root.absolutePath, sourceApk.absolutePath)
            return ApkWorkspace(info, root, context)
        }

        fun open(context: Context, root: File, label: String, packageName: String, sourceApk: String): ApkWorkspace {
            val info = WorkspaceInfo(root.name, label, packageName, root.absolutePath, sourceApk)
            return ApkWorkspace(info, root, context)
        }
    }

    fun decompile(): Result<Unit> = runCatching {
        if (fs.exists()) fs.deleteRecursively()
        fs.mkdirs()
        val entries = ZipUtils.unzip(originalApk, fs)

        // Load resources.arsc symbol table for manifest decoding
        val arscFile = File(fs, "resources.arsc")
        val arsc = if (arscFile.exists()) ArscReader.read(arscFile.readBytes()) else ArscReader.Table()
        File(root, "resource_symbols.txt").writeText(
            arsc.nameToId.entries.sortedBy { it.key }.joinToString("\n") { "${it.key}=0x${it.value.toString(16)}" }
        )

        // Decode binary AndroidManifest.xml into plain editable XML
        val manifest = File(fs, "AndroidManifest.xml")
        if (manifest.exists()) {
            val decoded = AxmlCodec.decode(manifest.readBytes(), arsc::resolve)
            manifest.writeText(decoded.xml)
        } else {
            manifest.writeText("<?xml version=\"1.0\" encoding=\"utf-8\"?>\n<manifest />\n")
        }

        // Disassemble every dex into smali directories
        val dexNames = entries.filter { it.matches(Regex("classes\\d*\\.dex")) }.sorted()
        for (dexName in dexNames) {
            val dexFile = File(fs, dexName)
            val outDir = File(fs, SmaliEngine.disassemblyDirName(dexName))
            SmaliEngine.disassemble(dexFile, outDir).onFailure { throw it }
            dexFile.delete()
        }

        // Remove stale signature files (we re-sign at rebuild)
        File(fs, "META-INF").listFiles()?.filter { f ->
            signatureSuffixes.any { f.name.endsWith(it, ignoreCase = true) }
        }?.forEach { it.delete() }
    }

    fun listFiles(maxResults: Int = 4000): List<String> {
        if (!fs.exists()) return emptyList()
        return fs.walkTopDown().filter { it.isFile }
            .map { it.relativeTo(fs).path.replace('\\', '/') }
            .sorted()
            .take(maxResults)
            .toList()
    }

    fun resolve(path: String): File? {
        val clean = path.replace('\\', '/').trim().removePrefix("/")
        if (clean.isEmpty() || clean.contains("..")) return null
        val file = File(fs, clean)
        if (!file.canonicalPath.startsWith(fs.canonicalPath)) return null
        return file
    }

    fun readFile(path: String, maxBytes: Int = 300_000): String? {
        val file = resolve(path) ?: return null
        if (!file.isFile) return null
        val ext = file.extension.lowercase()
        if (ext in binaryExtensions || file.length() > maxBytes * 4) {
            return "[binary file: ${file.name}, ${file.length()} bytes]"
        }
        val bytes = file.readBytes().take(maxBytes).toByteArray()
        return String(bytes, Charsets.UTF_8)
    }

    fun writeFile(path: String, content: String): Result<String> = runCatching {
        val file = resolve(path) ?: error("Invalid path: $path")
        file.parentFile?.mkdirs()
        file.writeText(content)
        file.relativeTo(fs).path
    }

    fun deleteFile(path: String): Result<String> = runCatching {
        val file = resolve(path) ?: error("Invalid path: $path")
        if (!file.delete()) error("Could not delete $path")
        path
    }

    fun searchText(query: String, pathPrefix: String = "", maxResults: Int = 120): List<String> {
        if (query.isBlank()) return emptyList()
        val results = mutableListOf<String>()
        val q = query.lowercase()
        for (rel in listFiles(20_000)) {
            if (pathPrefix.isNotEmpty() && !rel.startsWith(pathPrefix)) continue
            val ext = rel.substringAfterLast('.', "").lowercase()
            if (ext in binaryExtensions) continue
            val file = File(fs, rel)
            if (file.length() > 8_000_000) continue
            val lines = runCatching { file.readLines() }.getOrNull() ?: continue
            for ((idx, line) in lines.withIndex()) {
                if (line.length > 2000) continue
                if (line.contains(q, ignoreCase = true)) {
                    results.add("$rel:${idx + 1}: ${line.trim().take(240)}")
                    if (results.size >= maxResults) return results
                }
            }
        }
        return results
    }

    fun diff(): List<String> {
        data class Meta(val size: Long, val crc: Long)
        val originals = mutableMapOf<String, Meta>()
        ZipFile(originalApk).use { zip ->
            val e = zip.entries()
            while (e.hasMoreElements()) {
                val entry = e.nextElement()
                if (!entry.isDirectory) originals[entry.name] = Meta(entry.size, entry.crc)
            }
        }
        val current = listFiles(50_000).toSet()
        val changed = mutableListOf<String>()
        for (rel in current) {
            if (rel !in originals) { changed.add("+ $rel"); continue }
            if (rel == "AndroidManifest.xml") { changed.add("~ $rel"); continue }
            val file = File(fs, rel)
            val meta = originals[rel]!!
            if (file.length() != meta.size) {
                changed.add("~ $rel")
            } else {
                val crc = java.util.zip.CRC32().apply { update(file.readBytes()) }.value
                if (crc != meta.crc) changed.add("~ $rel")
            }
        }
        for (rel in originals.keys) {
            if (rel !in current && !rel.matches(Regex("classes\\d*\\.dex")) &&
                !signatureSuffixes.any { rel.endsWith(it, ignoreCase = true) }) {
                changed.add("- $rel")
            }
        }
        return changed.sorted()
    }

    /** Rebuilds smali, re-encodes the manifest, zipaligns and signs the APK. */
    fun rebuild(): Result<File> = runCatching {
        val arscFile = File(fs, "resources.arsc")
        val arsc = if (arscFile.exists()) ArscReader.read(arscFile.readBytes()) else ArscReader.Table()
        val manifestTextFile = File(fs, "AndroidManifest.xml")
        val originalManifestBytes = ZipFile(originalApk).use { zip ->
            zip.getEntry("AndroidManifest.xml")?.let { zip.getInputStream(it).use { i -> i.readBytes() } }
        }

        val entries = mutableListOf<ZipSource>()
        val fsFiles = listFiles(100_000).toSet()

        ZipFile(originalApk).use { zip ->
            val e = zip.entries()
            while (e.hasMoreElements()) {
                val entry = e.nextElement()
                val name = entry.name
                if (signatureSuffixes.any { name.endsWith(it, ignoreCase = true) }) continue
                if (name.matches(Regex("classes\\d*\\.dex"))) continue
                if (name == "AndroidManifest.xml") {
                    val xml = manifestTextFile.readText()
                    entries.add(ZipSource(name, AxmlCodec.encode(xml, originalManifestBytes, arsc::resolveReference)))
                    continue
                }
                if (name !in fsFiles) continue // deleted by user/agent
                val file = File(fs, name)
                entries.add(ZipSource(name, file.readBytes()))
            }
        }

        // Assemble smali directories back to dex files
        val smaliDirs = fs.listFiles()?.filter { it.isDirectory && (
            it.name == "smali" || it.name.matches(Regex("smali_classes\\d+"))
        ) }?.sortedBy { it.name } ?: emptyList()
        for (dir in smaliDirs) {
            val dexName = when (dir.name) {
                "smali" -> "classes.dex"
                else -> "classes" + dir.name.removePrefix("smali_classes") + ".dex"
            }
            val outDex = File(root, dexName)
            SmaliEngine.assemble(dir, outDex).onFailure { throw it }
            entries.add(ZipSource(dexName, outDex.readBytes(), stored = true))
        }

        // Add newly created files
        val known = entries.map { it.name }.toSet()
        for (rel in fsFiles) {
            if (rel !in known && rel != "AndroidManifest.xml") {
                entries.add(ZipSource(rel, File(fs, rel).readBytes()))
            }
        }

        val unsigned = File(root, "unsigned.apk")
        ZipUtils.writeAlignedApk(entries, unsigned)
        val signed = File(root, "output.apk")
        Signer.sign(context, unsigned, signed).onFailure { throw it }
        signed
    }
}
