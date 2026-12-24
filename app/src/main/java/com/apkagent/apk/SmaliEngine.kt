package com.apkagent.apk

import com.android.tools.smali.baksmali.Baksmali
import com.android.tools.smali.baksmali.BaksmaliOptions
import com.android.tools.smali.dexlib2.DexFileFactory
import com.android.tools.smali.dexlib2.Opcodes
import com.android.tools.smali.smali.Smali
import com.android.tools.smali.smali.SmaliOptions
import java.io.File

/** On-device baksmali / smali engine (no external Java runtime needed). */
object SmaliEngine {
    private const val API = 35

    fun disassemblyDirName(dexName: String): String = when (dexName) {
        "classes.dex" -> "smali"
        else -> "smali_classes" +
            dexName.removePrefix("classes").removeSuffix(".dex").ifEmpty { "2" }
    }

    fun disassemble(dexFile: File, outDir: File): Result<Unit> = runCatching {
        outDir.mkdirs()
        val opcodes = Opcodes.forApi(API)
        val dex = DexFileFactory.loadDexFile(dexFile, opcodes)
        val options = BaksmaliOptions().apply {
            apiLevel = API
            parameterRegisters = true
            debugInfo = true
            accessorComments = true
        }
        val ok = Baksmali.disassembleDexFile(dex, outDir, 1, options)
        if (!ok) error("baksmali failed on ${dexFile.name}")
    }

    fun assemble(smaliDir: File, outDex: File): Result<Unit> = runCatching {
        if (!smaliDir.exists()) return@runCatching
        outDex.parentFile?.mkdirs()
        val options = SmaliOptions().apply {
            apiLevel = API
            outputDexFile = outDex.absolutePath
            jobs = 1
            verboseErrors = true
        }
        val ok = Smali.assemble(options, listOf(smaliDir.absolutePath))
        if (!ok) error("smali assembly failed for ${smaliDir.name}")
        if (!outDex.exists() || outDex.length() == 0L) error("smali produced an empty dex for ${smaliDir.name}")
    }
}
