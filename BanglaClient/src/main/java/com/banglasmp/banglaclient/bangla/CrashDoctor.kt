package com.banglasmp.banglaclient.bangla

import android.content.Context
import java.io.File
import java.io.RandomAccessFile

/** গেম লগ পড়ে ক্র্যাশের কারণ বলে, আর নিরাপদ হলে পরের লঞ্চের জন্য সমাধান সেট করে */
object CrashDoctor {
    fun diagnose(context: Context, log: File, code: Int): String {
        val text = runCatching {
            RandomAccessFile(log, "r").use { f ->
                val size = minOf(f.length(), 300_000L).toInt()
                f.seek(f.length() - size)
                ByteArray(size).also { f.readFully(it) }.decodeToString()
            }
        }.getOrDefault("")
        val edit = banglaPrefs(context).edit()
        fun has(vararg keys: String) = keys.any { text.contains(it, ignoreCase = true) }
        val report = when {
            has("No space left on device", "ENOSPC") ->
                "Cause: your phone storage is full.\nFix: free at least 2 GB, then try again."
            has("OutOfMemoryError", "Could not reserve enough space", "Out of memory") || code == 137 -> {
                edit.putBoolean("low_memory_hint", true)
                "Cause: not enough memory.\nAuto fix: render distance will be lowered on the next launch.\nAlso close other apps and remove heavy mods."
            }
            has("Incompatible mods found", "ModResolutionException", "Missing or unsupported mandatory dependencies") -> {
                val lines = text.lineSequence()
                    .filter { it.contains("requires", true) || it.contains("Mod ID:", true) }
                    .take(4).joinToString("\n") { it.trim().take(160) }
                "Cause: a mod is incompatible or a required mod is missing.\n$lines\nFix: install the missing mod or remove the one listed."
            }
            has("Mixin apply failed", "MixinTransformerError", "InvalidMixinException") -> {
                val mod = Regex("([A-Za-z0-9_\\-]+)\\.mixins?\\.json").find(text)?.groupValues?.get(1)
                "Cause: a mod failed to load" + (mod?.let { " (likely: $it)" } ?: "") + ".\nFix: update or remove that mod."
            }
            has("UnsupportedClassVersionError") ->
                "Cause: wrong Java version.\nFix: in version settings set Java to Auto."
            has("ShaderCompile", "Failed to create window", "GLFW error", "OpenGL error", "libltw.so", "libgl4es") && code != 0 -> {
                val usedLtw = has("opengles3_ltw", "libltw.so")
                edit.putString("renderer_hint", if (usedLtw) "gl4es" else "ltw")
                "Cause: graphics renderer problem.\nAuto fix: the next launch will try " +
                    (if (usedLtw) "GL4ES (only works up to 1.21.4)" else "LTW") + ".\nAlso turn off shaders."
            }
            else -> "Cause: not recognised automatically.\nShare the log below to find it."
        }
        edit.apply()
        return report
    }
}
