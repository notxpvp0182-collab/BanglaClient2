package com.banglasmp.banglaclient.bangla

import android.content.Context
import com.banglasmp.banglaclient.setting.GameSettings
import com.banglasmp.banglaclient.setting.unit.getOrMin
import com.banglasmp.banglaclient.utils.platform.getTotalMemory
import java.io.File

/** ব্যবহারকারীর অনুমতিতে সমাধান, আগে ব্যাকআপ, পরে যাচাই; চাইলে ফিরিয়ে আনা যায় */
object Repair {
    private fun gameDir(context: Context) = banglaPrefs(context).getString("last_game_dir", null)?.let(::File)

    fun suspect(context: Context): File? {
        val id = banglaPrefs(context).getString("bad_mod", null)?.lowercase() ?: return null
        return File(gameDir(context) ?: return null, "mods").listFiles()
            ?.firstOrNull { it.name.endsWith(".jar") && it.name.lowercase().startsWith(id) }
    }

    fun safeSettings(context: Context): String = runCatching {
        val prefs = banglaPrefs(context)
        val options = gameDir(context)?.let { File(it, "options.txt") }?.takeIf { it.isFile }
        options?.copyTo(File(options.path + ".bak"), overwrite = true)
        val ram = if (getTotalMemory(context) / 1048576L < 2600) 640 else 1024
        prefs.edit().putInt("backup_ram", GameSettings.ramAllocation.getOrMin()).putBoolean("low_memory_hint", true).apply()
        GameSettings.ramAllocation.save(ram)
        GameSettings.showLogAutomatic.save(false)
        GameSettings.skipGameIntegrityCheck.save(false)
        check(GameSettings.ramAllocation.getOrMin() == ram)
        "Applied: RAM $ram MB, log overlay off, file check on. Low graphics on next launch. Launch again to test."
    }.getOrElse { "Repair failed, nothing else was changed: ${it.message}" }

    fun disableMod(context: Context): String {
        val jar = suspect(context) ?: return "No mod can be identified from the log"
        val off = File(jar.path + ".disabled")
        if (!jar.renameTo(off)) return "Could not disable ${jar.name}"
        banglaPrefs(context).edit().putString("disabled_mod", off.path).apply()
        return "Disabled ${jar.name}. Launch again to test."
    }

    fun undo(context: Context): String = runCatching {
        val prefs = banglaPrefs(context)
        prefs.getString("disabled_mod", null)?.let { File(it).renameTo(File(it.removeSuffix(".disabled"))) }
        gameDir(context)?.let { dir ->
            val backup = File(dir, "options.txt.bak")
            if (backup.isFile) backup.copyTo(File(dir, "options.txt"), overwrite = true)
        }
        val ram = prefs.getInt("backup_ram", 0)
        if (ram > 0) GameSettings.ramAllocation.save(ram)
        prefs.edit().remove("disabled_mod").remove("low_memory_hint").apply()
        "Previous settings restored"
    }.getOrElse { "Undo failed: ${it.message}" }
}
