package com.apkagent.apk

import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.charset.StandardCharsets
import kotlin.math.ceil

/**
 * Pure-Kotlin binary Android XML (AXML) decoder and encoder.
 * Works directly on Android ART — no aapt2 / external JVM required.
 */
object AxmlCodec {
    private const val RES_NULL_TYPE = 0x0000
    private const val RES_STRING_POOL_TYPE = 0x0001
    private const val RES_XML_TYPE = 0x0003
    private const val RES_XML_START_NAMESPACE_TYPE = 0x0100
    private const val RES_XML_END_NAMESPACE_TYPE = 0x0101
    private const val RES_XML_START_ELEMENT_TYPE = 0x0102
    private const val RES_XML_END_ELEMENT_TYPE = 0x0103
    private const val RES_XML_CDATA_TYPE = 0x0104
    private const val RES_XML_RESOURCE_MAP_TYPE = 0x0180
    private const val UTF8_FLAG = 0x00000100

    private const val TYPE_NULL = 0x00
    private const val TYPE_REFERENCE = 0x01
    private const val TYPE_ATTRIBUTE = 0x02
    private const val TYPE_STRING = 0x03
    private const val TYPE_FLOAT = 0x04
    private const val TYPE_DIMENSION = 0x05
    private const val TYPE_FRACTION = 0x06
    private const val TYPE_INT_DEC = 0x10
    private const val TYPE_INT_HEX = 0x11
    private const val TYPE_INT_BOOLEAN = 0x12
    private const val TYPE_INT_COLOR_ARGB8 = 0x1c
    private const val TYPE_INT_COLOR_RGB8 = 0x1d
    private const val TYPE_INT_COLOR_ARGB4 = 0x1e
    private const val TYPE_INT_COLOR_RGB4 = 0x1f

    private val ANDROID_NS = "http://schemas.android.com/apk/res/android"

    /** Known framework attribute resource IDs used when encoding new attributes. */
    private val FRAMEWORK_ATTRS = mapOf(
        "theme" to 0x01010000, "label" to 0x01010001, "icon" to 0x01010002,
        "name" to 0x01010003, "permission" to 0x01010006, "protectionLevel" to 0x01010009,
        "exported" to 0x01010010, "process" to 0x01010011, "taskAffinity" to 0x01010012,
        "multiprocess" to 0x01010013, "finishOnTaskLaunch" to 0x01010014,
        "allowTaskReparenting" to 0x01010015, "clearTaskOnLaunch" to 0x01010016,
        "excludeFromRecents" to 0x01010017, "authorities" to 0x01010018,
        "syncable" to 0x01010019, "initOrder" to 0x0101001a, "grantUriPermissions" to 0x0101001b,
        "enabled" to 0x0101000f, "debuggable" to 0x0101000f,
        "launchMode" to 0x01010020, "screenOrientation" to 0x0101001e,
        "configChanges" to 0x0101001f, "permissionGroup" to 0x01010007,
        "sharedUserId" to 0x01010004, "sharedUserLabel" to 0x01010005,
        "hasCode" to 0x0101000c, "persistent" to 0x0101000d, "allowBackup" to 0x0101000e,
        "testOnly" to 0x01010029,
        "usesCleartextTraffic" to 0x0101004e, "requestLegacyExternalStorage" to 0x0101004c,
        "networkSecurityConfig" to 0x0101004f, "fullBackupContent" to 0x01010050,
        "roundIcon" to 0x010100f4, "appCategory" to 0x010102e5,
        "isGame" to 0x0101036b, "extractNativeLibs" to 0x010104ee,
        "resizeableActivity" to 0x01010382, "directBootAware" to 0x010104ec,
        "colorMode" to 0x010103f8, "windowSoftInputMode" to 0x01010024,
        "noHistory" to 0x01010021, "autoRemoveFromRecents" to 0x0101038c,
        "hardwareAccelerated" to 0x01010025, "largeHeap" to 0x01010026,
        "vmSafeMode" to 0x0101002b, "supportsRtl" to 0x01010306,
        "uiOptions" to 0x010102ee, "backupAgent" to 0x0101000b,
        "killAfterRestore" to 0x01010008, "restoreAnyVersion" to 0x0101002d,
        "dataExtractionRules" to 0x01010605, "localeConfig" to 0x010105a6,
        "compileSdkVersion" to 0x01010572, "compileSdkVersionCodename" to 0x01010573,
        "versionCode" to 0x0101021b, "versionName" to 0x0101021c,
        "minSdkVersion" to 0x0101020c, "targetSdkVersion" to 0x01010270,
        "installLocation" to 0x010102b7, "required" to 0x01010289,
        "glEsVersion" to 0x01010286, "smallScreens" to 0x01010258,
        "normalScreens" to 0x01010257, "largeScreens" to 0x01010259,
        "anyDensity" to 0x0101025b, "reqFiveWayNav" to 0x01010228,
        "reqHardKeyboard" to 0x01010229, "reqKeyboardType" to 0x0101022a,
        "reqNavigation" to 0x0101022b, "reqTouchScreen" to 0x01010227,
        "usesFeature" to 0x01010027,
    )

    data class Decoded(val xml: String, val resourceIds: Map<String, Int>)

    fun decode(bytes: ByteArray, symbolResolver: ((Int) -> String?)? = null): Decoded {
        val buf = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        val strings = mutableListOf<String?>()
        val resourceIds = mutableMapOf<String, Int>()
        val namespaces = mutableMapOf<String, String>()
        val root = Node("__root__", null)
        val stack = ArrayDeque<Node>()
        stack.addLast(root)
        var pos = 0

        while (pos + 8 <= buf.limit()) {
            buf.position(pos)
            val type = buf.short.toInt() and 0xffff
            val headerSize = buf.short.toInt() and 0xffff
            val size = buf.int
            if (size < 8 || pos + size > buf.limit()) break
            val chunk = ByteArray(size)
            buf.position(pos)
            buf.get(chunk)
            val c = ByteBuffer.wrap(chunk).order(ByteOrder.LITTLE_ENDIAN)
            c.position(8)

            when (type) {
                RES_STRING_POOL_TYPE -> {
                    val count = c.int
                    val styleCount = c.int
                    val flags = c.int
                    val stringsStart = c.int
                    c.int // stylesStart
                    val offsets = IntArray(count) { c.int }
                    val utf8 = (flags and UTF8_FLAG) != 0
                    strings.clear()
                    for (i in 0 until count) {
                        val start = stringsStart + offsets[i]
                        if (start >= size) {
                            strings.add(null)
                            continue
                        }
                        strings.add(if (utf8) readUtf8String(c, start) else readUtf16String(c, start))
                    }
                    if (styleCount > 0) {
                        // styles are not needed for manifest decoding
                    }
                }
                RES_XML_RESOURCE_MAP_TYPE -> {
                    while (c.position() + 4 <= size) {
                        val id = c.int
                        val idx = (c.position() - 8) / 4 - 1
                        if (id != 0 && idx in strings.indices) {
                            strings[idx]?.let { resourceIds[it] = id }
                        }
                    }
                }
                RES_XML_START_NAMESPACE_TYPE -> {
                    c.position(16)
                    val prefix = str(strings, c.int)
                    val uri = str(strings, c.int)
                    if (prefix != null && uri != null) namespaces[prefix] = uri
                }
                RES_XML_END_NAMESPACE_TYPE -> {
                    c.position(16)
                    val prefix = str(strings, c.int)
                    if (prefix != null) namespaces.remove(prefix)
                }
                RES_XML_START_ELEMENT_TYPE -> {
                    c.position(16)
                    val nsIdx = c.int
                    val nameIdx = c.int
                    c.position(20)
                    val attrStart = c.short.toInt() and 0xffff
                    val attrSize = c.short.toInt() and 0xffff
                    val attrCount = c.short.toInt() and 0xffff
                    val tag = str(strings, nameIdx) ?: "tag"
                    val ns = str(strings, nsIdx)
                    val node = Node(tag, ns)
                    c.position(36 + attrStart)
                    for (i in 0 until attrCount) {
                        if (c.position() + attrSize > size) break
                        val start = c.position()
                        val aNs = str(strings, c.int)
                        val aName = str(strings, c.int)
                        val rawIdx = c.int
                        c.position(start + 12)
                        val valueSize = c.short.toInt() and 0xffff
                        c.get() // res0
                        val dataType = c.int and 0xff
                        val data = c.int
                        val raw = if (rawIdx >= 0) str(strings, rawIdx) else null
                        if (valueSize == 8 && aName != null) {
                            node.attrs.add(Node.Attr(aNs, aName, ResValue(dataType, data, raw)))
                        }
                        c.position(start + attrSize)
                    }
                    stack.last().children.add(node)
                    stack.addLast(node)
                }
                RES_XML_END_ELEMENT_TYPE -> {
                    if (stack.size > 1) stack.removeLast()
                }
                RES_XML_CDATA_TYPE -> {
                    c.position(16)
                    val dataIdx = c.int
                    c.position(24)
                    val dataType = c.int and 0xff
                    val data = c.int
                    val text = if (dataType == TYPE_STRING) {
                        str(strings, dataIdx) ?: str(strings, data)
                    } else {
                        formatValue(ResValue(dataType, data, null), symbolResolver)
                    }
                    if (!text.isNullOrEmpty()) stack.last().children.add(Node.Text(text))
                }
            }
            pos += align4(size)
        }

        val out = StringBuilder()
        out.append("<?xml version=\"1.0\" encoding=\"utf-8\"?>\n")
        namespaces.forEach { (prefix, uri) ->
            if (prefix != "xml") out.append("xmlns:$prefix=\"$uri\"\n")
        }
        root.children.forEach { render(it, out, 0, symbolResolver) }
        return Decoded(out.toString(), resourceIds)
    }

    private fun render(node: Any, out: StringBuilder, depth: Int, resolver: ((Int) -> String?)?) {
        val pad = "  ".repeat(depth)
        when (node) {
            is Node.Text -> out.append(escape(node.value)).append('\n')
            is Node -> {
                out.append(pad).append('<').append(node.tag)
                val nsPrefix = when (node.ns) {
                    ANDROID_NS -> "android:"
                    else -> null
                }
                if (nsPrefix != null) out.append(nsPrefix).append(node.tag)
                node.attrs.forEach { a ->
                    val prefix = when (a.ns) {
                        ANDROID_NS -> "android:"
                        null -> ""
                        else -> "ns:"
                    }
                    val value = formatValue(a.value, resolver)
                    out.append(' ').append(prefix).append(a.name).append("=\"").append(escape(value)).append('"')
                }
                val meaningful = node.children.filter { it !is Node.Text || it.value.isNotBlank() }
                if (meaningful.isEmpty()) {
                    out.append(" />\n")
                } else {
                    out.append(">\n")
                    node.children.forEach { render(it, out, depth + 1, resolver) }
                    out.append(pad).append("</")
                    if (nsPrefix != null) out.append(nsPrefix).append(node.tag) else out.append(node.tag)
                    out.append(">\n")
                }
            }
        }
    }

    private fun formatValue(v: ResValue, resolver: ((Int) -> String?)?): String = when (v.dataType) {
        TYPE_STRING -> v.rawString ?: ""
        TYPE_REFERENCE -> resolver?.invoke(v.data)?.let { "@$it" } ?: "@0x${v.data.toString(16)}"
        TYPE_ATTRIBUTE -> "?0x${v.data.toString(16)}"
        TYPE_INT_DEC -> v.data.toString()
        TYPE_INT_HEX -> "0x${v.data.toString(16)}"
        TYPE_INT_BOOLEAN -> if (v.data != 0) "true" else "false"
        TYPE_INT_COLOR_ARGB8 -> "#${(v.data.toLong() and 0xffffffff).toString(16).padStart(8, '0')}"
        TYPE_INT_COLOR_RGB8 -> "#${(v.data.toLong() and 0xffffff).toString(16).padStart(6, '0')}"
        TYPE_INT_COLOR_ARGB4 -> "#${(v.data.toLong() and 0xffff).toString(16).padStart(4, '0')}"
        TYPE_INT_COLOR_RGB4 -> "#${(v.data.toLong() and 0xfff).toString(16).padStart(3, '0')}"
        TYPE_FLOAT -> java.lang.Float.intBitsToFloat(v.data).toString()
        TYPE_DIMENSION, TYPE_FRACTION -> {
            val mantissa = ((v.data shr 8) and 0xffffff).toInt()
            val radix = (v.data shr 4) and 0x7
            val unit = v.data and 0xf
            val m = when (radix) {
                0 -> mantissa.toFloat() / (1 shl 8)
                1 -> mantissa.toFloat() / (1 shl 15)
                2 -> mantissa.toFloat()
                else -> mantissa.toFloat()
            }
            val suffix = arrayOf("px", "dp", "sp", "pt", "in", "mm")[unit.coerceAtMost(5)]
            "$m$suffix"
        }
        TYPE_NULL -> if (v.data == 0xffffffff.toInt()) "@empty" else "@null"
        else -> v.rawString ?: "0x${v.data.toString(16)}"
    }

    /** Encode plain XML text back into binary AXML. */
    fun encode(xml: String, original: ByteArray? = null, resolveResourceId: ((String) -> Int?)? = null): ByteArray {
        val knownIds = FRAMEWORK_ATTRS.toMutableMap()
        if (original != null) {
            runCatching { decode(original).resourceIds }.getOrNull()?.let { knownIds.putAll(it as Map<String, Int>) }
        }
        val root = parseXml(xml)
        val pool = StringPool()
        val chunks = ByteArrayOutputStream()
        writeInt(chunks, RES_NULL_TYPE)
        writeInt(chunks, 0) // placeholder total size

        val namespaces = linkedMapOf<String, String>()
        collectNamespaces(root, namespaces)
        namespaces.forEach { (prefix, uri) ->
            val chunk = ByteArrayOutputStream()
            writeInt(chunk, (16 shl 16) or RES_XML_START_NAMESPACE_TYPE)
            writeInt(chunk, 24)
            writeInt(chunk, 1) // line
            writeInt(chunk, -1)
            writeInt(chunk, pool.add(prefix))
            writeInt(chunk, pool.add(uri))
            chunks.write(chunk.toByteArray())
        }

        emitNode(root, chunks, pool, knownIds, resolveResourceId, namespaces)

        namespaces.keys.reversed().forEach { prefix ->
            val chunk = ByteArrayOutputStream()
            writeInt(chunk, (16 shl 16) or RES_XML_END_NAMESPACE_TYPE)
            writeInt(chunk, 24)
            writeInt(chunk, 1)
            writeInt(chunk, -1)
            writeInt(chunk, pool.add(prefix))
            writeInt(chunk, pool.add(namespaces[prefix]!!))
            chunks.write(chunk.toByteArray())
        }

        val all = chunks.toByteArray()
        val result = ByteArrayOutputStream()
        val resourceMap = ByteArrayOutputStream()
        repeat(pool.size()) { i ->
            val id = knownIds[pool[i]] ?: 0
            writeInt(resourceMap, id)
        }
        val poolBytes = pool.toBytes()
        val header = ByteArrayOutputStream()
        writeInt(header, (8 shl 16) or RES_XML_TYPE)
        writeInt(header, 8 + poolBytes.size + resourceMap.size() + all.size)
        result.write(header.toByteArray())
        result.write(poolBytes)
        result.write(resourceMap.toByteArray())
        result.write(all)
        return result.toByteArray()
    }

    private fun emitNode(
        node: Node, out: ByteArrayOutputStream, pool: StringPool,
        knownIds: Map<String, Int>, resolveId: ((String) -> Int?)?,
        namespaces: Map<String, String>,
    ) {
        if (node.tag != "__root__") {
            val prefix = namespaces.entries.firstOrNull { it.value == node.ns }?.key
            val tagName = if (prefix == "android") "android:${node.tag}" else node.tag
            val nsIdx = if (node.ns != null) pool.add(node.ns) else -1
            val nameIdx = pool.add(tagName)
            val attrs = node.attrs.map { a ->
                val aNs = if (a.ns == ANDROID_NS) pool.add(ANDROID_NS) else -1
                val prefixName = if (a.ns == ANDROID_NS) "android:${a.name}" else a.name
                val aName = pool.add(prefixName)
                val value = parseResValue(a.value.rawString ?: "", pool, knownIds, resolveId)
                EncodedAttr(aNs, aName, value)
            }
            val head = ByteArrayOutputStream()
            writeInt(head, (16 shl 16) or RES_XML_START_ELEMENT_TYPE)
            writeInt(head, 36 + attrs.size * 20)
            writeInt(head, 1) // lineNumber
            writeInt(head, -1) // comment
            writeInt(head, nsIdx)
            writeInt(head, nameIdx)
            writeShort(head, 20) // attributeStart
            writeShort(head, 20) // attributeSize
            writeShort(head, attrs.size)
            writeShort(head, 0) // idIndex
            writeShort(head, 0) // classIndex
            writeShort(head, 0) // styleIndex
            attrs.forEach { a ->
                writeInt(head, a.nsIdx)
                writeInt(head, a.nameIdx)
                writeInt(head, a.value.rawString?.let { pool.add(it) } ?: -1)
                writeShort(head, 8) // value size
                head.write(0) // res0
                head.write(a.value.dataType)
                writeInt(head, a.value.data)
            }
            out.write(head.toByteArray())
        }
        node.children.forEach { child ->
            if (child is Node) emitNode(child, out, pool, knownIds, resolveId, namespaces)
            else if (child is Node.Text && child.value.isNotBlank()) {
                val idx = pool.add(child.value)
                val chunk = ByteArrayOutputStream()
                writeInt(chunk, (16 shl 16) or RES_XML_CDATA_TYPE)
                writeInt(chunk, 28)
                writeInt(chunk, 1)
                writeInt(chunk, -1)
                writeInt(chunk, idx)
                writeShort(chunk, 8)
                chunk.write(0)
                chunk.write(TYPE_STRING)
                writeInt(chunk, idx)
                out.write(chunk.toByteArray())
            }
        }
        if (node.tag != "__root__") {
            val prefix = namespaces.entries.firstOrNull { it.value == node.ns }?.key
            val tagName = if (prefix == "android") "android:${node.tag}" else node.tag
            val nsIdx = if (node.ns != null) pool.add(node.ns) else -1
            val nameIdx = pool.add(tagName)
            val chunk = ByteArrayOutputStream()
            writeInt(chunk, (16 shl 16) or RES_XML_END_ELEMENT_TYPE)
            writeInt(chunk, 24)
            writeInt(chunk, 1)
            writeInt(chunk, -1)
            writeInt(chunk, nsIdx)
            writeInt(chunk, nameIdx)
            out.write(chunk.toByteArray())
        }
    }

    private class Node(
        val tag: String,
        val ns: String? = null,
        val attrs: MutableList<Attr> = mutableListOf(),
        val children: MutableList<Any> = mutableListOf(),
    ) {
        data class Attr(val ns: String?, val name: String, val value: ResValue)
        data class Text(val value: String)
    }

    private data class ResValue(val dataType: Int, val data: Int, val rawString: String?)
    private data class EncodedAttr(val nsIdx: Int, val nameIdx: Int, val value: ResValue)

    private fun parseResValue(
        text: String, pool: StringPool, knownIds: Map<String, Int>, resolveId: ((String) -> Int?)?,
    ): ResValue {
        val v = text.trim()
        if (v.startsWith("@+") || v.startsWith("@")) {
            val body = v.removePrefix("@+").removePrefix("@")
            val id = if (body.all { it.isDigit() }) body.toIntOrNull()
            else resolveId?.invoke(body) ?: parseHexId(body)
            if (id != null) return ResValue(TYPE_REFERENCE, id, v)
        }
        if (v.startsWith("?")) {
            val id = v.removePrefix("?").removePrefix("0x").toIntOrNull(16)
            if (id != null) return ResValue(TYPE_ATTRIBUTE, id, v)
        }
        if (v.startsWith("#")) {
            val hex = v.removePrefix("#")
            runCatching {
                when (hex.length) {
                    8 -> ResValue(TYPE_INT_COLOR_ARGB8, hex.toLong(16).toInt(), v)
                    6 -> ResValue(TYPE_INT_COLOR_RGB8, hex.toLong(16).toInt(), v)
                    4 -> ResValue(TYPE_INT_COLOR_ARGB4, hex.toLong(16).toInt(), v)
                    3 -> ResValue(TYPE_INT_COLOR_RGB4, hex.toLong(16).toInt(), v)
                    else -> ResValue(TYPE_STRING, 0, v)
                }
            }.onFailure { return ResValue(TYPE_STRING, 0, v) }.getOrNull()?.let { return it }
        }
        if (v.equals("true", true) || v.equals("false", true)) {
            return ResValue(TYPE_INT_BOOLEAN, if (v.equals("true", true)) -1 else 0, v)
        }
        if (v.toIntOrNull() != null) return ResValue(TYPE_INT_DEC, v.toInt(), v)
        if (v.startsWith("0x")) {
            val n = v.removePrefix("0x").toLongOrNull(16)
            if (n != null) return ResValue(TYPE_INT_HEX, n.toInt(), v)
        }
        // Framework plain strings (label, name, permission) use TYPE_STRING
        val idx = pool.add(v)
        return ResValue(TYPE_STRING, idx, v)
    }

    private fun parseHexId(body: String): Int? = runCatching {
        if (body.startsWith("0x")) body.substring(2).toLong(16).toInt()
        else null
    }.getOrNull()

    private class StringPool {
        private val map = linkedMapOf<String, Int>()
        private val list = mutableListOf<String>()

        fun add(value: String): Int {
            // Ensure android-prefixed strings sit in the pool exactly once
            return map.getOrPut(value) {
                val idx = list.size
                list.add(value)
                idx
            }
        }

        fun size(): Int = list.size
        operator fun get(i: Int): String = list[i]

        fun toBytes(): ByteArray {
            val data = ByteArrayOutputStream()
            val offsets = IntArray(list.size)
            list.forEachIndexed { i, s ->
                offsets[i] = data.size()
                val bytes = s.toByteArray(StandardCharsets.UTF_8)
                writeUtf8Len(data, bytes.size)
                writeUtf8Len(data, s.length)
                data.write(bytes)
                data.write(0)
            }
            while (data.size() % 4 != 0) data.write(0)
            val headerSize = 28 + offsets.size * 4
            val out = ByteArrayOutputStream()
            writeInt(out, (headerSize shl 16) or RES_STRING_POOL_TYPE)
            writeInt(out, headerSize + data.size())
            writeInt(out, list.size)
            writeInt(out, 0) // styleCount
            writeInt(out, UTF8_FLAG)
            writeInt(out, headerSize)
            writeInt(out, 0) // stylesStart
            offsets.forEach { writeInt(out, it) }
            out.write(data.toByteArray())
            return out.toByteArray()
        }
    }

    private fun collectNamespaces(node: Node, out: MutableMap<String, String>) {
        if (node.ns != null && !out.values.contains(node.ns)) {
            val prefix = when (node.ns) {
                ANDROID_NS -> "android"
                "http://schemas.android.com/apk/res-auto" -> "app"
                else -> "ns"
            }
            out.putIfAbsent(prefix, node.ns)
        }
        node.attrs.forEach { a ->
            if (a.ns != null && !out.values.contains(a.ns)) {
                out.putIfAbsent("android", a.ns)
            }
        }
        node.children.filterIsInstance<Node>().forEach { collectNamespaces(it, out) }
    }

    /** Minimal XML tokenizer: handles tags, attributes, text, comments, CDATA, XML prolog. */
    private fun parseXml(xml: String): Node {
        val root = Node("__root__")
        val stack = ArrayDeque<Node>()
        stack.addLast(root)
        var i = 0
        val n = xml.length
        while (i < n) {
            val lt = xml.indexOf('<', i)
            if (lt < 0) {
                val text = xml.substring(i).trim()
                if (text.isNotEmpty()) stack.last().children.add(Node.Text(unescape(text)))
                break
            }
            if (lt > i) {
                val text = xml.substring(i, lt).trim()
                if (text.isNotEmpty()) stack.last().children.add(Node.Text(unescape(text)))
            }
            when {
                xml.startsWith("<!--", lt) -> {
                    i = xml.indexOf("-->", lt + 4).let { if (it < 0) n else it + 3 }
                    continue
                }
                xml.startsWith("<![CDATA[", lt) -> {
                    val end = xml.indexOf("]]>", lt + 9)
                    val text = if (end < 0) xml.substring(lt + 9) else xml.substring(lt + 9, end)
                    stack.last().children.add(Node.Text(text))
                    i = if (end < 0) n else end + 3
                    continue
                }
                xml.startsWith("<?", lt) || xml.startsWith("<!", lt) -> {
                    val end = xml.indexOf('>', lt + 2)
                    i = if (end < 0) n else end + 1
                    continue
                }
                xml.startsWith("</", lt) -> {
                    val end = xml.indexOf('>', lt + 2)
                    if (stack.size > 1) stack.removeLast()
                    i = if (end < 0) n else end + 1
                    continue
                }
            }
            val end = findTagEnd(xml, lt)
            val content = xml.substring(lt + 1, end)
            val selfClosing = content.endsWith("/")
            val body = if (selfClosing) content.dropLast(1) else content
            val (tag, ns) = splitQName(body.trim().substringBeforeWhile { it.isWhitespace() })
            val node = Node(tag, ns)
            parseAttributes(body).forEach { (k, v) ->
                val (aName, aNs) = splitQName(k)
                node.attrs.add(Node.Attr(aNs, aName, ResValue(TYPE_STRING, 0, v)))
            }
            stack.last().children.add(node)
            if (!selfClosing) stack.addLast(node)
            i = end + 1
        }
        return root
    }

    private fun findTagEnd(s: String, start: Int): Int {
        var quote = 0.toChar()
        var i = start + 1
        while (i < s.length) {
            val c = s[i]
            if (quote != 0.toChar()) {
                if (c == quote) quote = 0.toChar()
            } else if (c == '"' || c == '\'') quote = c
            else if (c == '>') return i
            i++
        }
        return s.length
    }

    private fun parseAttributes(body: String): List<Pair<String, String>> {
        val result = mutableListOf<Pair<String, String>>()
        var i = body.indexOfFirst { it.isWhitespace() }
        val n = body.length
        while (i >= 0 && i < n) {
            while (i < n && body[i].isWhitespace()) i++
            if (i >= n) break
            val keyStart = i
            while (i < n && !body[i].isWhitespace() && body[i] != '=') i++
            val key = body.substring(keyStart, i)
            while (i < n && body[i].isWhitespace()) i++
            if (i >= n || body[i] != '=') continue
            i++
            while (i < n && body[i].isWhitespace()) i++
            if (i >= n) break
            val q = body[i]
            if (q != '"' && q != '\'') continue
            i++
            val valStart = i
            while (i < n && body[i] != q) i++
            result.add(key to body.substring(valStart, i).let(::unescape))
            i++
        }
        return result
    }

    private fun splitQName(name: String): Pair<String, String?> {
        val idx = name.indexOf(':')
        return if (idx > 0) {
            val prefix = name.substring(0, idx)
            val local = name.substring(idx + 1)
            local to when (prefix) {
                "android" -> ANDROID_NS
                "app" -> "http://schemas.android.com/apk/res-auto"
                else -> null
            }
        } else name to null
    }

    private fun str(pool: List<String?>, idx: Int): String? =
        if (idx >= 0 && idx < pool.size) pool[idx] else null

    private fun readUtf8String(buf: ByteBuffer, start: Int): String {
        buf.position(start)
        val len = readUtf8Len(buf)
        if (len <= 0 || start + len > buf.limit()) return ""
        val bytes = ByteArray(len)
        buf.get(bytes)
        return String(bytes, StandardCharsets.UTF_8)
    }

    private fun readUtf16String(buf: ByteBuffer, start: Int): String {
        buf.position(start)
        val len = (buf.short.toInt() and 0xffff) * 2
        if (start + len > buf.limit()) return ""
        val bytes = ByteArray(len)
        buf.get(bytes)
        return String(bytes, StandardCharsets.UTF_16LE)
    }

    private fun readUtf8Len(buf: ByteBuffer): Int {
        val first = buf.get().toInt() and 0xff
        return if ((first and 0x80) == 0) first
        else ((first and 0x7f) shl 8) or (buf.get().toInt() and 0xff)
    }

    private fun writeUtf8Len(out: ByteArrayOutputStream, len: Int) {
        if (len < 0x80) out.write(len)
        else {
            out.write(0x80 or ((len shr 8) and 0x7f))
            out.write(len and 0xff)
        }
    }

    private fun escape(s: String): String = buildString {
        for (c in s) when (c) {
            '&' -> append("&amp;")
            '<' -> append("&lt;")
            '>' -> append("&gt;")
            '"' -> append("&quot;")
            '\'' -> append("&apos;")
            else -> append(c)
        }
    }

    private fun unescape(s: String): String = s
        .replace("&amp;", "&").replace("&lt;", "<").replace("&gt;", ">")
        .replace("&quot;", "\"").replace("&apos;", "'")

    private fun align4(v: Int): Int = ceil(v / 4.0).toInt() * 4

    private fun writeInt(out: ByteArrayOutputStream, v: Int) {
        out.write(v and 0xff); out.write((v shr 8) and 0xff)
        out.write((v shr 16) and 0xff); out.write((v shr 24) and 0xff)
    }

    private fun writeShort(out: ByteArrayOutputStream, v: Int) {
        out.write(v and 0xff); out.write((v shr 8) and 0xff)
    }

    private inline fun String.substringBeforeWhile(whileFn: (Char) -> Boolean): String {
        var idx = 0
        while (idx < length && !whileFn(this[idx])) idx++
        return substring(0, idx)
    }
}
