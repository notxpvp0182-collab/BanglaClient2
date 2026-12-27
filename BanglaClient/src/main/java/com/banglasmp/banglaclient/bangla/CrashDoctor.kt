package com.banglasmp.banglaclient.bangla

import android.content.Context
import com.banglasmp.banglaclient.setting.GameSettings
import com.banglasmp.banglaclient.utils.platform.getTotalMemory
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
        edit.remove("bad_mod")
        val report = when {
            has("Caught error loading resourcepacks") && has("ExceptionInInitializerError") ->
                "Cause: the game failed while loading models, so the loading screen never finishes.\nFix: try without mods and share this log."
            has("unsafe memory access") ->
                "Cause: memory access fault (common on 32-bit phones).\nThis version patches it in the game library. If it still happens, tap Auto Fix."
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
                mod?.let { edit.putString("bad_mod", it) }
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

    /** বাটন চাপলে: কম মেমরি সেটিং, আর দোষী মোড থাকলে সেটি বন্ধ */
    fun autoFix(context: Context): String {
        val prefs = banglaPrefs(context)
        prefs.edit().putBoolean("low_memory_hint", true).apply()
        val totalMb = getTotalMemory(context) / 1048576L
        val safeRam = if (totalMb < 2600) 640 else 1024
        GameSettings.ramAllocation.save(safeRam)
        GameSettings.showLogAutomatic.save(false)
        val bad: String? = null //মোড বন্ধ করতে ব্যবহারকারীর অনুমতি লাগে (Console > Auto Fix)
        val dir = prefs.getString("last_game_dir", null)
        val disabled = if (bad != null && dir != null) {
            File(dir, "mods").listFiles().orEmpty()
                .filter { it.name.endsWith(".jar") && it.name.lowercase().startsWith(bad) }
                .filter { it.renameTo(File(it.path + ".disabled")) }
                .map { it.name }
        } else emptyList()
        return "Fixed: RAM ${safeRam}MB, low graphics, log overlay off" +
            (if (disabled.isEmpty()) "" else ", disabled ${disabled.joinToString()}") + ". Now tap Restart."
    }
}
