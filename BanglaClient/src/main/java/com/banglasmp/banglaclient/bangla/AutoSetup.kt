package com.banglasmp.banglaclient.bangla

import android.content.Context
import com.banglasmp.banglaclient.game.renderer.renderers.GL4ESRenderer
import com.banglasmp.banglaclient.game.renderer.renderers.LTWRenderer
import java.io.File

private const val PREFS = "bangla_client"

fun banglaPrefs(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

/** ফোন ও গেম ভার্সন দেখে রেন্ডারার ও গ্রাফিক্স সেটিং ঠিক করে */
object AutoSetup {
    /** (major, minor, patch)。অচেনা হলে নতুন ভার্সন ধরা হয় */
    private fun parse(mc: String?): Triple<Int, Int, Int> {
        val snapshot = Regex("^(\\d{2})w\\d{2}").find(mc.orEmpty())
        if (snapshot != null) {
            val year = snapshot.groupValues[1].toInt()
            return if (year < 21) Triple(1, 16, 0) else if (year < 25) Triple(1, 20, 0) else Triple(1, 21, 5)
        }
        val n = Regex("^(\\d+)\\.(\\d+)(?:\\.(\\d+))?").find(mc.orEmpty())?.groupValues
            ?: return if (mc.orEmpty().startsWith("b") || mc.orEmpty().startsWith("a") || mc.orEmpty().startsWith("rd")) Triple(1, 0, 0) else Triple(99, 0, 0)
        return Triple(n[1].toInt(), n[2].toInt(), n[3].toIntOrNull() ?: 0)
    }

    fun pickRenderer(context: Context, mc: String?, saved: String, glesMajor: Int): String {
        val (major, minor, patch) = parse(mc)
        val modern = major > 1 || minor >= 17
        val needsLtw = major > 1 || minor > 21 || (minor == 21 && patch >= 5)
        val gl4es = GL4ESRenderer.getUniqueIdentifier()
        val ltw = LTWRenderer.getUniqueIdentifier()
        //ক্র্যাশের পর পরামর্শ দেওয়া রেন্ডারার একবার অগ্রাধিকার পায়
        val hint = banglaPrefs(context).getString("renderer_hint", null)
        val wanted = when {
            hint == "gl4es" && !needsLtw -> gl4es
            hint == "ltw" && modern -> ltw
            saved.isBlank() -> if (modern) ltw else gl4es
            saved == gl4es && needsLtw -> ltw
            saved == ltw && !modern -> gl4es
            else -> saved
        }
        return if (wanted == ltw && glesMajor < 3) gl4es else wanted
    }

    /** কম RAM বা মেমরি ক্র্যাশের পরে রেন্ডার দূরত্ব কমায় */
    fun tuneOptions(context: Context, gameDir: File, totalRamMb: Int) {
        val prefs = banglaPrefs(context)
        val afterOom = prefs.getBoolean("low_memory_hint", false)
        prefs.edit().putString("last_game_dir", gameDir.absolutePath).apply()
        if (totalRamMb >= 3500 && !afterOom) return
        val target = if (afterOom) 4 else 6
        runCatching {
            val file = File(gameDir, "options.txt")
            val lines = if (file.isFile) file.readLines().toMutableList() else mutableListOf()
            fun cap(key: String, max: Int) {
                val i = lines.indexOfFirst { it.startsWith("$key:") }
                if (i < 0) lines.add("$key:$max")
                else if ((lines[i].substringAfter(':').toIntOrNull() ?: 0) > max) lines[i] = "$key:$max"
            }
            cap("renderDistance", target)
            cap("simulationDistance", 5)
            fun addIfMissing(key: String, value: String) {
                if (lines.none { it.startsWith("$key:") }) lines.add("$key:$value")
            }
            addIfMissing("maxFps", "60")
            addIfMissing("particles", "1")
            addIfMissing("entityShadows", "false")
            addIfMissing("mipmapLevels", "0")
            gameDir.mkdirs()
            file.writeText(lines.joinToString("\n", postfix = "\n"))
            prefs.edit().remove("low_memory_hint").apply()
        }
    }
}
