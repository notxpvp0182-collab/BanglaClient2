/*
 * Bangla Client - GPL-3.0
 */
package com.movtery.zalithlauncher.ui.screens.content.home

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.movtery.zalithlauncher.R
import com.movtery.zalithlauncher.game.version.multiplayer.pingServer
import com.movtery.zalithlauncher.game.version.multiplayer.resolve
import com.movtery.zalithlauncher.path.GLOBAL_CLIENT
import com.movtery.zalithlauncher.setting.GameSettings
import com.movtery.zalithlauncher.setting.RendererSettings
import com.movtery.zalithlauncher.utils.network.ServerAddress
import com.movtery.zalithlauncher.utils.network.safeBodyAsText
import com.movtery.zalithlauncher.utils.platform.bytesToMB
import com.movtery.zalithlauncher.utils.platform.getTotalMemory
import io.ktor.client.request.get
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import org.json.JSONObject

private const val CONFIG_URL =
    "https://raw.githubusercontent.com/notxpvp0182-collab/BanglaClient2/main/server.json"
private const val DEFAULT_ADDRESS = "play.banglasmp.fun:25958"

private data class BanglaStatus(
    val address: String = DEFAULT_ADDRESS,
    val news: String = "",
    val line: String = "সার্ভার চেক করা হচ্ছে…"
)

/** হোম পেজের লোগো, Bangla SMP-র লাইভ প্লেয়ার সংখ্যা ও ফোনের সেটিং */
@Composable
fun BanglaBanner(onPlay: (String) -> Unit, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val status by produceState(BanglaStatus()) {
        //শুধু স্ক্রিন চালু থাকলে প্রতি ৩০ সেকেন্ডে চেক, তাই গেম চলার সময় কোনো খরচ নেই
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            try {
                val json = JSONObject(GLOBAL_CLIENT.get(CONFIG_URL).safeBodyAsText())
                value = value.copy(
                    address = json.optString("address", DEFAULT_ADDRESS),
                    news = json.optString("news", "")
                )
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
            }
            while (true) {
                value = value.copy(
                    line = try {
                        val result = pingServer(ServerAddress.parse(value.address).resolve(), timeoutMillis = 8000)
                        "অনলাইন: ${result.status.players.online}/${result.status.players.max} জন খেলছে, পিং ${result.pingMs} ms"
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Exception) {
                        "সার্ভারে এখন সংযোগ করা যাচ্ছে না"
                    }
                )
                delay(30_000)
            }
        }
    }
    val ramGb = ((getTotalMemory(context).bytesToMB() + 512) / 1024).toInt()

    Row(
        modifier = modifier
            .padding(start = 12.dp, top = 12.dp, end = 12.dp)
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(Brush.horizontalGradient(listOf(Color(0xFF00573F), Color(0xFF0B6B35), Color(0xFFA5121B))))
            .padding(10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Image(
            painter = painterResource(R.drawable.img_launcher),
            contentDescription = "Bangla Client",
            modifier = Modifier.size(76.dp).clip(RoundedCornerShape(14.dp))
        )
        Column(modifier = Modifier.weight(1f)) {
            Text("Bangla SMP", color = Color.White, style = MaterialTheme.typography.titleMedium)
            Text(status.line, color = Color.White, style = MaterialTheme.typography.bodyMedium)
            if (status.news.isNotBlank()) {
                Text(status.news, color = Color.White, style = MaterialTheme.typography.bodySmall, maxLines = 2)
            }
            Text(
                "ফোন: ${ramGb}GB, গেম RAM ${GameSettings.ramAllocation.getValue()}MB, রেজোলিউশন ${RendererSettings.resolutionRatio.state}%",
                color = Color.White.copy(alpha = 0.8f),
                style = MaterialTheme.typography.labelSmall
            )
            Text(
                "Zalith Launcher 2-এর অনানুষ্ঠানিক পরিবর্তিত সংস্করণ",
                color = Color.White.copy(alpha = 0.7f),
                style = MaterialTheme.typography.labelSmall
            )
        }
        Button(
            onClick = { onPlay(status.address) },
            colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Color(0xFF00573F))
        ) {
            Text("জয়েন করুন")
        }
    }
}
