package com.banglasmp.banglaclient.ui.screens.content.home

import android.content.Context
import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import com.banglasmp.banglaclient.bangla.banglaPrefs
import com.banglasmp.banglaclient.game.version.installed.Version
import com.banglasmp.banglaclient.game.version.installed.VersionsManager
import com.banglasmp.banglaclient.game.version.multiplayer.pingServer
import com.banglasmp.banglaclient.game.version.multiplayer.resolve
import com.banglasmp.banglaclient.path.GLOBAL_CLIENT
import com.banglasmp.banglaclient.path.PathManager
import com.banglasmp.banglaclient.utils.network.ServerAddress
import com.banglasmp.banglaclient.utils.network.safeBodyAsText
import io.ktor.client.request.get
import java.io.File
import java.util.zip.ZipFile
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import org.json.JSONObject

//সার্ভার ঠিকানা স্থির; পোর্ট SRV রেকর্ড বা স্ট্যাটাস সাইট থেকে আসে
private const val BANGLA_HOST = "play.banglasmp.net"
private val Accent = Color(0xFF35C46A)

private data class ServerState(
    val address: String,
    val detail: String = "Checking...",
    val online: Boolean = false,
    val icon: ImageBitmap? = null
)

/** গেমের লগ থেকে সাম্প্রতিক খেলা সার্ভার (নতুনটা আগে) */
private fun recentServers(context: Context, versions: List<Version>): List<String> {
    val prefs = banglaPrefs(context)
    val pattern = Regex("Connecting to ([A-Za-z0-9._\\-]+), (\\d+)")
    val found = versions.map { File(it.getGameDir(), "logs/latest.log") }
        .distinct().filter { it.isFile }.sortedByDescending { it.lastModified() }
        .flatMap { file ->
            runCatching {
                file.useLines { lines ->
                    lines.mapNotNull { pattern.find(it) }
                        .map { m -> m.groupValues[1].trimEnd('.') + if (m.groupValues[2] == "25565") "" else ":" + m.groupValues[2] }
                        .toList().asReversed()
                }
            }.getOrDefault(emptyList())
        }
    val saved = prefs.getString("recent", "").orEmpty().split('\n').filter { it.isNotBlank() }
    val all = (found + saved).distinct()
        .filterNot { it.lowercase().startsWith("play.banglasmp.") }
        .take(5)
    prefs.edit().putString("recent", all.joinToString("\n")).apply()
    return all
}

/** ব্যবহারকারীর নিজের গেম ফাইল থেকে ওই ভার্সনের টাইটেল ব্যাকগ্রাউন্ড */
private fun versionPanorama(version: Version): ImageBitmap? {
    if (PathManager.FILE_LAUNCHER_BACKGROUND.exists()) return null
    val mc = version.getVersionInfo()?.minecraftVersion
    val jars = listOfNotNull(
        version.getClientJar(),
        mc?.let { File(version.getVersionPath().parentFile, "$it/$it.jar") }
    )
    return jars.filter { it.isFile }.firstNotNullOfOrNull { jar ->
        runCatching {
            ZipFile(jar).use { zip ->
                zip.getEntry("assets/minecraft/textures/gui/title/background/panorama_0.png")?.let { entry ->
                    zip.getInputStream(entry).use { BitmapFactory.decodeStream(it)?.asImageBitmap() }
                }
            }
        }.getOrNull()
    }
}

private suspend fun query(address: String): ServerState = try {
    val resolved = ServerAddress.parse(address).resolve()
    val result = pingServer(resolved, timeoutMillis = 8000)
    ServerState(
        address = address,
        detail = "${result.status.players.online}/${result.status.players.max} players  |  port ${resolved.port}  |  ${result.pingMs} ms",
        online = true,
        icon = result.status.favicon?.icon?.let { BitmapFactory.decodeByteArray(it, 0, it.size)?.asImageBitmap() }
    )
} catch (e: CancellationException) {
    throw e
} catch (_: Exception) {
    try {
        val json = JSONObject(GLOBAL_CLIENT.get("https://api.mcsrvstat.us/3/$address").safeBodyAsText())
        check(json.getBoolean("online"))
        val port = json.getInt("port")
        val players = json.getJSONObject("players")
        val host = address.substringBefore(':')
        ServerState("$host:$port", "${players.getInt("online")}/${players.getInt("max")} players  |  port $port", true)
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        ServerState(address, "Offline or unreachable")
    }
}

@Composable
private fun ServerRow(name: String, address: String, featured: Boolean, onJoin: (String) -> Unit) {
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val state by produceState(ServerState(address), address) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            while (true) {
                val next = withContext(Dispatchers.IO) { query(address) }
                value = next.copy(icon = next.icon ?: value.icon)
                delay(30_000)
            }
        }
    }
    val shape = RoundedCornerShape(16.dp)
    Row(
        modifier = Modifier.fillMaxWidth().clip(shape)
            .background(Color(0xE60E1214))
            .border(1.dp, if (featured) Accent else Color(0xFF252C30), shape)
            .padding(if (featured) 14.dp else 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        val iconModifier = Modifier.size(if (featured) 64.dp else 44.dp).clip(RoundedCornerShape(10.dp))
        val icon = state.icon
        if (icon != null) {
            Image(bitmap = icon, contentDescription = null, modifier = iconModifier)
        } else {
            Box(iconModifier.background(Color(0xFF1D2326)), contentAlignment = Alignment.Center) {
                Text(name.take(1).uppercase(), color = Accent, style = MaterialTheme.typography.titleLarge)
            }
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                name, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis,
                style = if (featured) MaterialTheme.typography.titleLarge else MaterialTheme.typography.titleSmall
            )
            Text(
                state.detail,
                color = if (state.online) Accent else Color(0xFF9AA4A8),
                style = MaterialTheme.typography.bodySmall
            )
        }
        Button(
            onClick = { onJoin(state.address) },
            colors = ButtonDefaults.buttonColors(containerColor = Accent, contentColor = Color.Black)
        ) { Text("Join") }
    }
}

@Composable
fun BanglaHome(onJoin: (String) -> Unit, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val versions by VersionsManager.versions.collectAsStateWithLifecycle()
    val current by VersionsManager.currentVersion.collectAsStateWithLifecycle()
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val recent by produceState(emptyList<String>(), versions) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            value = withContext(Dispatchers.IO) { recentServers(context, versions) }
        }
    }
    val background by produceState<ImageBitmap?>(null, current) {
        value = withContext(Dispatchers.IO) { current?.let { versionPanorama(it) } }
    }

    Box(modifier = modifier.padding(12.dp).clip(RoundedCornerShape(20.dp))) {
        background?.let {
            Image(bitmap = it, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.matchParentSize())
            Box(Modifier.matchParentSize().background(Color(0x99000000)))
        }
        Column(
            modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            ServerRow("Bangla SMP", BANGLA_HOST, featured = true, onJoin = onJoin)
            if (recent.isNotEmpty()) {
                Text("Recently played", color = Color.White, style = MaterialTheme.typography.titleSmall)
                recent.forEach { address ->
                    key(address) { ServerRow(address.substringBefore(':'), address, featured = false, onJoin = onJoin) }
                }
            }
        }
    }
}
