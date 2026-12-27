package com.banglasmp.banglaclient.ui.bangla

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import com.banglasmp.banglaclient.R
import com.banglasmp.banglaclient.game.account.AccountsManager
import com.banglasmp.banglaclient.game.version.installed.VersionsManager
import com.banglasmp.banglaclient.ui.screens.content.elements.PlayerFace
import com.banglasmp.banglaclient.ui.screens.content.home.versionPanorama

val Accent = Color(0xFF2FE36A)
val Muted = Color(0xFFA9AEBB)
val PanelShape = RoundedCornerShape(16.dp)

fun Modifier.panel(shape: androidx.compose.ui.graphics.Shape = PanelShape): Modifier =
    clip(shape).background(Color(0xF012151B)).border(1.dp, Color(0xFF262C36), shape)

enum class BanglaTab(val label: String) { Home("Home"), Profiles("Profiles"), Browse("Browse"), Accounts("Accounts"), Settings("Settings") }

/** নিজের ছবি না থাকলে বর্তমান ভার্সনের ব্যাকগ্রাউন্ড */
@Composable
fun VersionBackdrop() {
    BackgroundChoice.load(androidx.compose.ui.platform.LocalContext.current)
    val current by VersionsManager.currentVersion.collectAsStateWithLifecycle()
    var face by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) {
        while (true) {
            kotlinx.coroutines.delay(15_000)
            face = (face + 1) % 4
        }
    }
    val choice = BackgroundChoice.value
    val image by produceState<ImageBitmap?>(null, current, face, choice) {
        value = withContext(Dispatchers.IO) {
            when {
                choice.startsWith("art:") -> com.banglasmp.banglaclient.bangla.versionArtwork(choice.removePrefix("art:"))
                choice.startsWith("face:") -> current?.let { versionPanorama(it, choice.removePrefix("face:").toInt()) }
                else -> current?.let { version ->
                    versionPanorama(version, face)
                        ?: version.getVersionInfo()?.minecraftVersion?.let { com.banglasmp.banglaclient.bangla.versionArtwork(it) }
                }
            }
        }
    }
    Box(Modifier.fillMaxSize().background(Color(0xFF07080A))) {
        androidx.compose.animation.Crossfade(image, animationSpec = androidx.compose.animation.core.tween(900), label = "backdrop") {
            if (it != null) Image(it, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        }
        Box(Modifier.fillMaxSize().background(Color(0x7306080B)))
    }
}

@Composable
fun BanglaTopBar(
    selected: BanglaTab?,
    showBack: Boolean,
    onBack: () -> Unit,
    onTab: (BanglaTab) -> Unit,
    tasksActive: Boolean,
    onTasks: () -> Unit
) {
    val account by AccountsManager.currentAccountFlow.collectAsStateWithLifecycle()
    Row(
        modifier = Modifier.fillMaxWidth().height(52.dp).padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        if (showBack) {
            Box(Modifier.size(40.dp).panel().clickable(onClick = onBack), contentAlignment = Alignment.Center) {
                Text("‹", color = Color.White, fontSize = 24.sp)
            }
        }
        Image(painterResource(R.drawable.img_launcher), null, Modifier.size(40.dp).clip(RoundedCornerShape(8.dp)))
        Text("BanglaClient", color = Color.White, fontWeight = FontWeight.Bold, fontFamily = Heading, fontSize = 16.sp, maxLines = 1)
        Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
            Row(Modifier.panel().horizontalScroll(rememberScrollState()).padding(3.dp)) {
                BanglaTab.entries.forEach { tab ->
                    Column(
                        modifier = Modifier.clip(RoundedCornerShape(10.dp))
                            .background(if (tab == selected) Color(0xFF1F252E) else Color.Transparent)
                            .clickable { onTab(tab) }.padding(horizontal = 12.dp, vertical = 5.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(tab.label, color = if (tab == selected) Color.White else Muted, fontSize = 13.sp, maxLines = 1)
                        Box(Modifier.width(28.dp).height(2.dp).background(if (tab == selected) Accent else Color.Transparent))
                    }
                }
            }
        }
        if (tasksActive) {
            Box(Modifier.size(40.dp).panel().clickable(onClick = onTasks), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(Modifier.size(20.dp), color = Accent, strokeWidth = 2.dp)
            }
        }
        Row(
            modifier = Modifier.height(40.dp).panel().clickable { onTab(BanglaTab.Accounts) }.padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            account?.let {
                PlayerFace(account = it, avatarSize = 24.dp)
                Spacer(Modifier.width(8.dp))
            }
            Text(account?.username ?: "Sign in", color = Color.White, fontSize = 13.sp, maxLines = 1,
                overflow = TextOverflow.Ellipsis, modifier = Modifier.widthIn(max = 90.dp))
        }
        val activity = androidx.compose.ui.platform.LocalContext.current as? android.app.Activity
        Row(Modifier.height(40.dp).panel()) {
            Box(Modifier.size(36.dp, 40.dp).clickable { activity?.moveTaskToBack(true) }, contentAlignment = Alignment.Center) {
                Text("\u2013", color = Color.White, fontSize = 18.sp)
            }
            Box(Modifier.size(36.dp, 40.dp).clickable { activity?.finishAffinity() }, contentAlignment = Alignment.Center) {
                Icon(painterResource(R.drawable.ic_close), "Close", Modifier.size(18.dp), tint = Color.White)
            }
        }
    }
}

@Composable
private fun RowScope.BottomItem(icon: Int, label: String, active: Boolean, onClick: () -> Unit) {
    val tint = if (active) Accent else Muted
    Column(
        modifier = Modifier.weight(1f).fillMaxHeight().clickable(onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(painterResource(icon), null, Modifier.size(20.dp), tint = tint)
        Text(label, color = tint, fontSize = 11.sp)
        Box(Modifier.width(72.dp).height(2.dp).background(if (active) Accent else Color.Transparent))
    }
}

@Composable
fun BanglaBottomBar(
    selected: BanglaTab?,
    onTab: (BanglaTab) -> Unit,
    onMultiplayer: () -> Unit,
    onFiles: () -> Unit,
    onTasks: () -> Unit
) {
    var more by remember { mutableStateOf(false) }
    Row(Modifier.padding(horizontal = 12.dp, vertical = 4.dp).fillMaxWidth().height(48.dp).panel()) {
        BottomItem(R.drawable.ic_home_filled, "Home", selected == BanglaTab.Home) { onTab(BanglaTab.Home) }
        BottomItem(R.drawable.ic_dashboard_filled, "Browse", selected == BanglaTab.Browse) { onTab(BanglaTab.Browse) }
        BottomItem(R.drawable.ic_person_filled, "Accounts", selected == BanglaTab.Accounts) { onTab(BanglaTab.Accounts) }
        Box(Modifier.weight(1f).fillMaxHeight()) {
            Row(Modifier.fillMaxSize()) {
                BottomItem(R.drawable.ic_more_horiz, "More", false) { more = true }
            }
            DropdownMenu(expanded = more, onDismissRequest = { more = false }) {
                listOf("Profiles" to { onTab(BanglaTab.Profiles) }, "Settings" to { onTab(BanglaTab.Settings) },
                    "Multiplayer" to onMultiplayer, "File manager" to onFiles, "Tasks" to onTasks
                ).forEach { (label, action) ->
                    DropdownMenuItem(text = { Text(label) }, onClick = { more = false; action() })
                }
            }
        }
    }
}
