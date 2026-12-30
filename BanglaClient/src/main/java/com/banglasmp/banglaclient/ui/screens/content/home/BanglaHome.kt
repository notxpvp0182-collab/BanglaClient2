package com.banglasmp.banglaclient.ui.screens.content.home

import android.content.Context
import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import android.widget.Toast
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import com.banglasmp.banglaclient.R
import com.banglasmp.banglaclient.bangla.banglaPrefs
import com.banglasmp.banglaclient.game.version.installed.Version
import com.banglasmp.banglaclient.game.version.installed.VersionsManager
import com.banglasmp.banglaclient.game.version.multiplayer.pingServer
import com.banglasmp.banglaclient.game.version.multiplayer.resolve
import com.banglasmp.banglaclient.path.GLOBAL_CLIENT
import com.banglasmp.banglaclient.path.PathManager
import com.banglasmp.banglaclient.ui.bangla.Accent
import com.banglasmp.banglaclient.ui.bangla.Ink
import com.banglasmp.banglaclient.ui.bangla.Muted
import com.banglasmp.banglaclient.ui.bangla.PanelShape
import com.banglasmp.banglaclient.ui.bangla.panel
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
internal fun versionPanorama(version: Version, face: Int = 0): ImageBitmap? {
    if (PathManager.FILE_LAUNCHER_BACKGROUND.exists()) return null
    val mc = version.getVersionInfo()?.minecraftVersion
    val jars = listOfNotNull(
        version.getClientJar(),
        mc?.let { File(version.getVersionPath().parentFile, "$it/$it.jar") }
    )
    return jars.filter { it.isFile }.firstNotNullOfOrNull { jar ->
        runCatching {
            ZipFile(jar).use { zip ->
                zip.getEntry("assets/minecraft/textures/gui/title/background/panorama_$face.png")?.let { entry ->
                    zip.getInputStream(entry).use {
                        val options = BitmapFactory.Options().apply {
                            inSampleSize = 2
                            inPreferredConfig = android.graphics.Bitmap.Config.RGB_565
                        }
                        BitmapFactory.decodeStream(it, null, options)?.asImageBitmap()
                    }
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
            .panel(shape)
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
                name, color = Ink, maxLines = 1, overflow = TextOverflow.Ellipsis,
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
private fun QuickAction(icon: Int, label: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier.height(46.dp).panel().clickable(onClick = onClick),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        Icon(painterResource(icon), null, Modifier.size(20.dp), tint = Muted)
        Spacer(Modifier.width(10.dp))
        Text(label, color = Ink, style = MaterialTheme.typography.labelLarge)
    }
}

@Composable
fun BanglaHome(
    onLaunch: (Version?) -> Unit,
    onJoin: (String) -> Unit,
    onProfiles: () -> Unit,
    onMods: (Version) -> Unit,
    onSettings: () -> Unit,
    onConsole: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val versions by VersionsManager.versions.collectAsStateWithLifecycle()
    val current by VersionsManager.currentVersion.collectAsStateWithLifecycle()
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val recent by produceState(emptyList<String>(), versions) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            value = withContext(Dispatchers.IO) { recentServers(context, versions) }
        }
    }
    val server by produceState(ServerState(BANGLA_HOST)) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            while (true) {
                value = withContext(Dispatchers.IO) { query(BANGLA_HOST) }
                delay(30_000)
            }
        }
    }

    Column(
        modifier = modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Column(Modifier.fillMaxWidth()) {
            Row {
                Text("Bangla", color = Ink, fontSize = 40.sp, fontWeight = FontWeight.ExtraBold, fontFamily = com.banglasmp.banglaclient.ui.bangla.Heading)
                Text("Client", color = Accent, fontSize = 40.sp, fontWeight = FontWeight.ExtraBold, fontFamily = com.banglasmp.banglaclient.ui.bangla.Heading)
            }
            Text("Play • Mod • Enjoy", color = Muted, style = MaterialTheme.typography.bodyMedium)
            Spacer(Modifier.height(6.dp))
            var picker by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.panel(CircleShape).clickable { onJoin(server.address) }.padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(Modifier.size(10.dp).clip(CircleShape).background(if (server.online) Accent else Color.Gray))
                Spacer(Modifier.width(8.dp))
                Text(
                    if (server.online) server.detail.substringBefore("  |") + " online" else server.detail,
                    color = Ink, style = MaterialTheme.typography.labelLarge
                )
            }
                Row(
                    modifier = Modifier.panel(CircleShape).clickable { picker = true }.padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(painterResource(R.drawable.ic_image_outlined), null, Modifier.size(16.dp), tint = Accent)
                    Spacer(Modifier.width(6.dp))
                    Text("Backgrounds", color = Ink, style = MaterialTheme.typography.labelLarge)
                }
            }
            if (picker) com.banglasmp.banglaclient.ui.bangla.BackgroundPicker { picker = false }
        }

        val column = Modifier.widthIn(max = 460.dp).fillMaxWidth()
        val launchInk = if (Accent.luminance() > .18f) Color(0xFF06170D) else Color.White
        Row(
            modifier = column.height(56.dp).clip(PanelShape).background(Accent.copy(alpha = .90f))
                .border(1.5.dp, Accent, PanelShape)
                .clickable { if (current != null) onLaunch(current) else onProfiles() }
                .padding(horizontal = 18.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Spacer(Modifier.weight(1f))
            Icon(painterResource(R.drawable.ic_play_arrow_filled), null, Modifier.size(28.dp), tint = launchInk)
            Spacer(Modifier.width(10.dp))
            Text(if (current == null) "Create instance" else "Launch Game", color = launchInk, fontSize = 18.sp, fontFamily = com.banglasmp.banglaclient.ui.bangla.Heading, fontWeight = FontWeight.Bold)
            Spacer(Modifier.weight(1f))
            Text("›", color = launchInk, fontSize = 26.sp)
        }
        Row(
            modifier = column.panel().clickable(onClick = onProfiles).padding(horizontal = 16.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Image(painterResource(R.drawable.img_minecraft), null, Modifier.size(36.dp))
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(current?.getVersionName() ?: "No instance yet", color = Ink, maxLines = 1,
                    overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleSmall)
                Text(
                    current?.getVersionInfo()?.let { info ->
                        listOfNotNull(info.minecraftVersion, info.primaryLoader?.loader?.displayName).joinToString(" • ")
                    } ?: "Tap to create one",
                    color = Muted, style = MaterialTheme.typography.bodySmall
                )
            }
            Text("⌄", color = Ink, fontSize = 20.sp)
        }
        Row(Modifier.widthIn(max = 510.dp).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            QuickAction(R.drawable.ic_extension_outlined, "Mods", { current?.let(onMods) ?: onProfiles() }, Modifier.weight(1f))
            QuickAction(R.drawable.ic_settings_filled, "Settings", onSettings, Modifier.weight(1f))
            QuickAction(R.drawable.ic_terminal_outlined, "Console", {
                val log = current?.let { File(it.getGameDir(), "logs/latest.log") }
                if (log != null && log.isFile) onConsole(log.absolutePath)
                else Toast.makeText(context, "No game log yet", Toast.LENGTH_SHORT).show()
            }, Modifier.weight(1f))
        }
        Column(column, verticalArrangement = Arrangement.spacedBy(8.dp)) {
            var showServers by remember { mutableStateOf(false) }
            com.banglasmp.banglaclient.ui.bangla.Chip(if (showServers) "Hide servers" else "Servers and recent games") { showServers = !showServers }
            if (showServers) ServerRow("Bangla SMP", BANGLA_HOST, featured = true, onJoin = onJoin)
            if (showServers && recent.isNotEmpty()) {
                Text("Recently played", color = Ink, style = MaterialTheme.typography.titleSmall)
                recent.forEach { address ->
                    key(address) { ServerRow(address.substringBefore(':'), address, featured = false, onJoin = onJoin) }
                }
            }
        }
    }
}
