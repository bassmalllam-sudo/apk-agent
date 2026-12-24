package com.apkagent.apk

import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.util.zip.CRC32
import java.util.zip.Deflater
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import kotlin.math.max

data class ZipSource(val name: String, val data: ByteArray, val stored: Boolean = false)

object ZipUtils {
    private val ALWAYS_STORED = setOf("resources.arsc")
    private val STORED_SUFFIXES = listOf(".so", ".png", ".jpg", ".jpeg", ".webp", ".gif", ".mp3", ".mp4", ".ttf", ".otf")

    fun unzip(apk: File, dest: File): List<String> {
        dest.mkdirs()
        val names = mutableListOf<String>()
        ZipFile(apk).use { zip ->
            val entries = zip.entries()
            while (entries.hasMoreElements()) {
                val entry = entries.nextElement()
                val safe = entry.name.replace('\\', '/').removePrefix("/")
                if (safe.isEmpty() || safe.contains("..")) continue
                val out = File(dest, safe)
                if (entry.isDirectory) {
                    out.mkdirs()
                    continue
                }
                out.parentFile?.mkdirs()
                zip.getInputStream(entry).use { input ->
                    FileOutputStream(out).use { output -> input.copyTo(output, 64 * 1024) }
                }
                names.add(safe)
            }
        }
        return names
    }

    /** Writes a 4-byte aligned APK ZIP (equivalent to zipalign -p 4). */
    fun writeAlignedApk(entries: List<ZipSource>, outFile: File) {
        outFile.parentFile?.mkdirs()
        FileOutputStream(outFile).use { out ->
            val central = ByteArrayOutputStream()
            val ordered = entries.sortedWith(
                compareBy<ZipSource> { priority(it.name) }.thenBy { it.name }
            )
            for (entry in ordered) {
                val nameBytes = entry.name.toByteArray(Charsets.UTF_8)
                val stored = entry.stored || ALWAYS_STORED.contains(entry.name) ||
                    STORED_SUFFIXES.any { entry.name.endsWith(it, ignoreCase = true) }
                val crc = CRC32().apply { update(entry.data) }.value.toInt()
                val payload = if (stored) entry.data else deflate(entry.data)
                val method = if (stored) ZipEntry.STORED else ZipEntry.DEFLATED
                val localOffset = out.channel.position().toInt()

                // Always add >= 4 bytes of extra padding with the Android zipalign header id 0xD935
                val base = localOffset + 30 + nameBytes.size + 4
                val pad = 4 + ((4 - (base % 4)) % 4)
                val extra = ByteArray(pad)
                extra[0] = 0x35.toByte(); extra[1] = 0xD9.toByte() // 0xD935 little endian
                extra[2] = (pad - 4).toByte()
                extra[3] = 0.toByte()

                writeHeader(out, 0x04034b50)
                writeShort(out, 20) // version needed
                writeShort(out, 0x0800) // UTF-8 filenames
                writeShort(out, method)
                writeShort(out, 0) // time
                writeShort(out, 0x0021) // date (1980-01-01)
                writeInt(out, crc)
                writeInt(out, payload.size)
                writeInt(out, entry.data.size)
                writeShort(out, nameBytes.size)
                writeShort(out, pad)
                out.write(nameBytes)
                out.write(extra)
                out.write(payload)

                writeHeader(central, 0x02014b50)
                writeShort(central, 20) // version made by
                writeShort(central, 20) // version needed
                writeShort(central, 0x0800)
                writeShort(central, method)
                writeShort(central, 0)
                writeShort(central, 0x0021)
                writeInt(central, crc)
                writeInt(central, payload.size)
                writeInt(central, entry.data.size)
                writeShort(central, nameBytes.size)
                writeShort(central, 0) // extra len in central dir
                writeShort(central, 0) // comment
                writeShort(central, 0) // disk
                writeShort(central, 0) // internal attrs
                writeInt(central, 0) // external attrs
                writeInt(central, localOffset)
                central.write(nameBytes)
            }
            val cd = central.toByteArray()
            val cdOffset = out.channel.position().toInt()
            out.write(cd)
            writeHeader(out, 0x06054b50)
            writeShort(out, 0)
            writeShort(out, 0)
            writeShort(out, ordered.size)
            writeShort(out, ordered.size)
            writeInt(out, cd.size)
            writeInt(out, cdOffset)
            writeShort(out, 0)
        }
    }

    private fun priority(name: String): Int = when {
        name == "AndroidManifest.xml" -> 0
        name == "resources.arsc" -> 1
        name.startsWith("classes") && name.endsWith(".dex") -> 2
        name.startsWith("META-INF/") -> 9
        else -> 5
    }

    private fun deflate(data: ByteArray): ByteArray {
        val deflater = Deflater(Deflater.DEFAULT_COMPRESSION)
        deflater.setInput(data)
        deflater.finish()
        val out = ByteArrayOutputStream(max(data.size / 2, 256))
        val buf = ByteArray(16 * 1024)
        while (!deflater.finished()) {
            val n = deflater.deflate(buf)
            out.write(buf, 0, n)
        }
        deflater.end()
        return out.toByteArray()
    }

    private fun writeHeader(out: java.io.OutputStream, v: Int) = writeInt(out, v)

    private fun writeInt(out: java.io.OutputStream, v: Int) {
        out.write(v and 0xff); out.write((v shr 8) and 0xff)
        out.write((v shr 16) and 0xff); out.write((v shr 24) and 0xff)
    }

    private fun writeShort(out: java.io.OutputStream, v: Int) {
        out.write(v and 0xff); out.write((v shr 8) and 0xff)
    }
}
