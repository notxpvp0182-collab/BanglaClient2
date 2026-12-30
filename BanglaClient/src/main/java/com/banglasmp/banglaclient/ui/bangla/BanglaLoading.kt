package com.banglasmp.banglaclient.ui.bangla
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.banglasmp.banglaclient.R
@Composable
fun BanglaLoading() {
    Box(Modifier.fillMaxSize()) {
        Image(painterResource(R.drawable.bangla_forest), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0x99070A10), Color(0xF0070A10)))))
        Column(Modifier.align(Alignment.Center).widthIn(max = 340.dp).padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Image(painterResource(R.drawable.img_launcher), null, Modifier.size(68.dp))
            Text("BanglaClient", color = Color.White, fontFamily = Heading, fontWeight = FontWeight.Bold, fontSize = 30.sp)
            Text("Your next adventure awaits", color = Color(0xFFBFC5D1), fontSize = 13.sp)
            LinearProgressIndicator(Modifier.fillMaxWidth().padding(top = 12.dp), color = Color(0xFF2FE36A))
            Text("Preparing your launcher…", color = Color(0xFFBFC5D1), fontSize = 11.sp)
        }
    }
}
