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
import androidx.compose.ui.graphics.luminance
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
import com.banglasmp.banglaclient.game.account.Account
import com.banglasmp.banglaclient.game.account.AccountsManager
import com.banglasmp.banglaclient.game.account.getAccountTypeName
import com.banglasmp.banglaclient.game.version.installed.Version
import com.banglasmp.banglaclient.game.version.installed.VersionsManager
import com.banglasmp.banglaclient.ui.screens.content.elements.PlayerFace
import com.banglasmp.banglaclient.ui.screens.content.home.versionPanorama

@Composable
private fun PageHeader(title: String, subtitle: String, actions: @Composable RowScope.() -> Unit) {
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        if (maxWidth >= 600.dp) Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Column(Modifier.weight(1f)) {
                Text(title, color = Ink, fontSize = 27.sp, fontFamily = Heading, fontWeight = FontWeight.Bold)
                Text(subtitle, color = Muted, fontSize = 12.sp)
            }
            actions()
        } else Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(title, color = Ink, fontSize = 23.sp, fontFamily = Heading, fontWeight = FontWeight.Bold)
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp), content = actions)
        }
    }
}

@Composable
private fun GreenButton(text: String, onClick: () -> Unit) {
    Box(Modifier.clip(PanelShape).background(Accent).clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 10.dp)) {
        Text(text, color = if (Accent.luminance() > .18f) Color.Black else Color.White, fontWeight = FontWeight.Bold, fontSize = 13.sp)
    }
}

@Composable
private fun OutlineButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Box(modifier.panel().clickable(onClick = onClick).padding(horizontal = 14.dp, vertical = 9.dp), contentAlignment = Alignment.Center) {
        Text(text, color = Ink, fontSize = 13.sp, maxLines = 1)
    }
}

@Composable
private fun ProfileCard(version: Version, selected: Boolean, onSelect: () -> Unit, onPlay: () -> Unit, onEdit: () -> Unit) {
    val image by produceState<ImageBitmap?>(null, version) {
        value = withContext(Dispatchers.IO) {
            versionPanorama(version)
                ?: version.getVersionInfo()?.minecraftVersion?.let { com.banglasmp.banglaclient.bangla.versionArtwork(it) }
        }
    }
    Box(
        Modifier.fillMaxWidth().aspectRatio(1.35f).clip(PanelShape).background(Color(0xFF15191F))
            .border(if (selected) 2.dp else 1.dp, if (selected) Accent else Color(0xFF272C35), PanelShape)
            .clickable(onClick = onSelect)
    ) {
        Image(painterResource(com.banglasmp.banglaclient.R.drawable.bangla_forest), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        image?.let { Image(it, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
        Box(Modifier.align(Alignment.TopEnd).padding(6.dp).panel(CircleShape).clickable(onClick = onEdit).padding(horizontal = 8.dp, vertical = 2.dp)) {
            Text("⋯", color = Ink)
        }
        Row(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth().background(Color(0xCC0B0E12)).padding(start = 10.dp, end = 6.dp, top = 4.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(version.getVersionName(), color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.sp,
                maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
            Box(Modifier.size(30.dp).clip(CircleShape).clickable(onClick = onPlay), contentAlignment = Alignment.Center) {
                androidx.compose.material3.Icon(
                    androidx.compose.ui.res.painterResource(com.banglasmp.banglaclient.R.drawable.ic_play_arrow_filled),
                    "Play", Modifier.size(22.dp), tint = Accent
                )
            }
        }
    }
}

@Composable
fun BanglaProfiles(onPlay: (Version) -> Unit, onEdit: (Version) -> Unit, onNew: () -> Unit, onManage: () -> Unit) {
    val versions by VersionsManager.versions.collectAsStateWithLifecycle()
    val current by VersionsManager.currentVersion.collectAsStateWithLifecycle()
    var search by remember { mutableStateOf("") }
    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        PageHeader("Profiles", "Manage your Minecraft profiles in one place.") {
            OutlineButton("Manage", onManage)
            GreenButton("+ New instance", onNew)
        }
        SearchBox(search, "Search profiles", Modifier.fillMaxWidth()) { search = it }
        if (versions.isEmpty()) {
            Box(Modifier.fillMaxWidth().height(90.dp).panel().clickable(onClick = onNew), contentAlignment = Alignment.Center) {
                Text("+  NEW INSTANCE", color = Muted, fontWeight = FontWeight.Bold)
            }
        }
        LazyVerticalGrid(
            columns = GridCells.Adaptive(140.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            items(versions.filter { it.getVersionName().contains(search, true) }, key = { it.getVersionPath().absolutePath }) { version ->
                ProfileCard(
                    version = version,
                    selected = version == current,
                    onSelect = { VersionsManager.saveVersion(version) },
                    onPlay = { VersionsManager.saveVersion(version); onPlay(version) },
                    onEdit = { onEdit(version) }
                )
            }
        }
    }
}

@Composable
fun BanglaAccounts(
    accounts: List<Account>, currentAccount: Account?, onSelected: (Account) -> Unit,
    onOpenWardrobe: (Account) -> Unit, onRefresh: (Account) -> Unit, onCopyUuid: (Account) -> Unit,
    onDelete: (Account) -> Unit, onAdd: () -> Unit
) {
    val current = currentAccount
    var sortByName by remember { mutableStateOf(false) }
    var search by remember { mutableStateOf("") }
    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        PageHeader("Player Accounts", "Manage your Microsoft accounts and offline profiles in one place.") {
            GreenButton("+ Add Account", onAdd)
        }
        Box(Modifier.fillMaxWidth().panel().padding(horizontal = 14.dp, vertical = 10.dp)) {
            if (search.isEmpty()) Text("Search accounts...", color = Muted, fontSize = 14.sp)
            androidx.compose.foundation.text.BasicTextField(
                value = search, onValueChange = { search = it }, singleLine = true,
                textStyle = androidx.compose.ui.text.TextStyle(color = Ink, fontSize = 14.sp),
                cursorBrush = androidx.compose.ui.graphics.SolidColor(Accent),
                modifier = Modifier.fillMaxWidth()
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Chip(if (sortByName) "Name A–Z" else "Current first") { sortByName = !sortByName }
            Text("${accounts.size} accounts", color = Muted, fontSize = 12.sp)
        }
        val shown = accounts.filter { it.username.contains(search, ignoreCase = true) }.let {
            if (sortByName) it.sortedBy { account -> account.username.lowercase() }
            else it.sortedByDescending { account -> account.uniqueUUID == current?.uniqueUUID }
        }
        LazyVerticalGrid(
            columns = GridCells.Adaptive(300.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            items(shown, key = { it.uniqueUUID }) { account ->
                val active = account.uniqueUUID == current?.uniqueUUID
                Column(
                    Modifier.fillMaxWidth().height(145.dp).panel()
                        .border(if (active) 1.5.dp else 0.dp, if (active) Accent else Color.Transparent, PanelShape)
                        .clickable { onSelected(account) }.padding(12.dp),
                    verticalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        PlayerFace(account = account, avatarSize = 48.dp)
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(account.username, color = Ink, fontWeight = FontWeight.Bold, fontSize = 17.sp, maxLines = 1)
                            Text(getAccountTypeName(account), color = Muted, fontSize = 12.sp)
                        }
                        if (active) Box(Modifier.size(22.dp).clip(CircleShape).background(Accent), contentAlignment = Alignment.Center) {
                            Text("✓", color = Color.Black, fontSize = 12.sp)
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlineButton("Skins", { onOpenWardrobe(account) }, Modifier.weight(1f))
                        var menu by remember { mutableStateOf(false) }
                        Box {
                            OutlineButton("•••", { menu = true })
                            DropdownMenu(menu, { menu = false }) {
                                DropdownMenuItem(text = { Text("Refresh account") }, onClick = { menu = false; onRefresh(account) })
                                DropdownMenuItem(text = { Text("Copy UUID") }, onClick = { menu = false; onCopyUuid(account) })
                                DropdownMenuItem(text = { Text("Remove account") }, onClick = { menu = false; onDelete(account) })
                            }
                        }
                    }
                }
            }
            item {
                Box(Modifier.fillMaxWidth().height(145.dp).border(1.dp, Color(0xFF3A404B), PanelShape).clip(PanelShape).clickable(onClick = onAdd),
                    contentAlignment = Alignment.Center) {
                    Text("+\nADD ACCOUNT", color = Muted, fontWeight = FontWeight.Bold,
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                }
            }
        }
    }
}
