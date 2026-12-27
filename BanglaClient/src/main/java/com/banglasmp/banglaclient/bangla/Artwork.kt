package com.banglasmp.banglaclient.bangla

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import com.banglasmp.banglaclient.path.GLOBAL_CLIENT
import com.banglasmp.banglaclient.path.PathManager
import com.banglasmp.banglaclient.utils.network.safeBodyAsText
import io.ktor.client.request.get
import io.ktor.client.statement.bodyAsBytes
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONObject
import java.io.File

private const val HOST = "https://launchercontent.mojang.com"

/** Mojang-এর অফিসিয়াল আপডেট ছবি; একবার নামালে ক্যাশ থেকে আসে */
suspend fun versionArtwork(mc: String): ImageBitmap? = runCatching {
    val dir = File(PathManager.DIR_CACHE, "bc_art").apply { mkdirs() }
    val image = File(dir, mc.replace(Regex("[^A-Za-z0-9._-]"), "_") + ".img")
    if (!image.isFile) withTimeoutOrNull(15_000) {
        val index = File(dir, "notes.json")
        if (!index.isFile || System.currentTimeMillis() - index.lastModified() > 86_400_000L) {
            index.writeText(GLOBAL_CLIENT.get("$HOST/v2/javaPatchNotes.json").safeBodyAsText())
        }
        val entries = JSONObject(index.readText()).getJSONArray("entries")
        val entry = (0 until entries.length()).map { entries.getJSONObject(it) }.firstOrNull { it.optString("version") == mc }
        if (entry != null) image.writeBytes(GLOBAL_CLIENT.get(HOST + entry.getJSONObject("image").getString("url")).bodyAsBytes())
    }
    val options = BitmapFactory.Options().apply { inPreferredConfig = Bitmap.Config.RGB_565 }
    if (image.isFile) BitmapFactory.decodeFile(image.path, options)?.asImageBitmap() else null
}.getOrNull()
