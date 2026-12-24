package com.apkagent.apk

import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.charset.StandardCharsets

/**
 * Lightweight resources.arsc reader: extracts resource symbol names ("string/app_name" -> 0x7f0e0001)
 * and string values. Used for resolving @string/... references in AndroidManifest.xml.
 */
object ArscReader {
    private const val RES_TABLE_TYPE = 0x0002
    private const val RES_STRING_POOL_TYPE = 0x0001
    private const val RES_TABLE_PACKAGE_TYPE = 0x0200
    private const val RES_TABLE_TYPE_TYPE = 0x0201

    data class Table(
        val idToName: Map<Int, String> = emptyMap(),
        val nameToId: Map<String, Int> = emptyMap(),
        val strings: List<String> = emptyList(),
    ) {
        fun resolve(id: Int): String? = idToName[id]
        fun resolveReference(name: String): Int? = nameToId[name.removePrefix("@")]
    }

    fun read(bytes: ByteArray): Table {
        val idToName = HashMap<Int, String>()
        val nameToId = HashMap<String, Int>()
        val allStrings = ArrayList<String>()
        val buf = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        if (buf.remaining() < 8) return Table()
        val rootType = buf.short.toInt() and 0xffff
        buf.short // headerSize
        val rootSize = buf.int
        if (rootType != RES_TABLE_TYPE || rootSize > buf.limit()) return Table()

        val limit = minOf(rootSize, buf.limit())
        var pos = 8
        while (pos + 8 <= limit) {
            buf.position(pos)
            val type = buf.short.toInt() and 0xffff
            val headerSize = buf.short.toInt() and 0xffff
            val size = buf.int
            if (size < 8 || pos + size > limit) break
            when (type) {
                RES_TABLE_PACKAGE_TYPE -> {
                    val pkg = ByteBuffer.wrap(bytes, pos, size).order(ByteOrder.LITTLE_ENDIAN)
                    pkg.position(8)
                    val pkgId = pkg.int
                    pkg.position(12)
                    val nameBytes = ByteArray(256)
                    pkg.get(nameBytes)
                    val pkgName = String(nameBytes, StandardCharsets.UTF_16LE).substringBefore('\u0000')
                    val typeStringsOffset = pkg.int
                    pkg.int // lastPublicType
                    val keyStringsOffset = pkg.int
                    pkg.int // lastPublicKey
                    val typeIdOffset = pkg.int

                    val typeNames = readStringPool(bytes, pos + typeStringsOffset, limit - pos - typeStringsOffset)
                    val keyNames = readStringPool(bytes, pos + keyStringsOffset, limit - pos - keyStringsOffset)
                    allStrings.addAll(keyNames.filter { it.isNotBlank() })

                    var tPos = pos + headerSize
                    val pkgEnd = pos + size
                    while (tPos + 8 <= pkgEnd) {
                        val tBuf = ByteBuffer.wrap(bytes, tPos, pkgEnd - tPos).order(ByteOrder.LITTLE_ENDIAN)
                        val tType = tBuf.short.toInt() and 0xffff
                        val tHeader = tBuf.short.toInt() and 0xffff
                        val tSize = tBuf.int
                        if (tSize < 8 || tPos + tSize > pkgEnd) break
                        if (tType == RES_TABLE_TYPE_TYPE && tHeader >= 20) {
                            tBuf.position(16)
                            val typeId = (tBuf.get().toInt() and 0xff) + typeIdOffset
                            val entryCount = tBuf.int
                            val typeName = typeNames.getOrNull(typeId - 1) ?: "type"
                            if (entryCount in 1..500_000) {
                                for (entryId in 0 until entryCount) {
                                    val key = keyNames.getOrNull(entryId) ?: continue
                                    if (key.isBlank()) continue
                                    val id = (pkgId shl 24) or (typeId shl 16) or entryId
                                    val full = "$typeName/$key"
                                    idToName.putIfAbsent(id, full)
                                    nameToId.putIfAbsent(full, id)
                                    nameToId.putIfAbsent("$pkgName:$full", id)
                                }
                            }
                        }
                        tPos += tSize
                    }
                }
            }
            pos += size
        }
        return Table(idToName, nameToId, allStrings)
    }

    private fun readStringPool(bytes: ByteArray, offset: Int, available: Int): List<String> {
        if (offset < 0 || offset + 28 > bytes.size || available < 28) return emptyList()
        val buf = ByteBuffer.wrap(bytes, offset, minOf(available, bytes.size - offset))
            .order(ByteOrder.LITTLE_ENDIAN)
        val type = buf.short.toInt() and 0xffff
        buf.short
        val size = buf.int
        if (type != RES_STRING_POOL_TYPE || size > buf.capacity()) return emptyList()
        val count = buf.int
        buf.int // styleCount
        val flags = buf.int
        val stringsStart = buf.int
        if (count < 0 || count > 1_000_000) return emptyList()
        val utf8 = (flags and 0x100) != 0
        val offsets = IntArray(count) { buf.int }
        val result = ArrayList<String>(count)
        for (i in 0 until count) {
            val start = stringsStart + offsets[i]
            if (start < 0 || start >= size) { result.add(""); continue }
            buf.position(start)
            result.add(if (utf8) readUtf8(buf, size) else readUtf16(buf, size))
        }
        return result
    }

    private fun readUtf8(buf: ByteBuffer, limit: Int): String {
        val len = readUtf8Len(buf)
        if (len <= 0 || buf.position() + len > limit) return ""
        val b = ByteArray(len)
        buf.get(b)
        return String(b, StandardCharsets.UTF_8)
    }

    private fun readUtf16(buf: ByteBuffer, limit: Int): String {
        val len = (buf.short.toInt() and 0xffff) * 2
        if (buf.position() + len > limit) return ""
        val b = ByteArray(len)
        buf.get(b)
        return String(b, StandardCharsets.UTF_16LE)
    }

    private fun readUtf8Len(buf: ByteBuffer): Int {
        val first = buf.get().toInt() and 0xff
        return if ((first and 0x80) == 0) first
        else ((first and 0x7f) shl 8) or (buf.get().toInt() and 0xff)
    }
}
