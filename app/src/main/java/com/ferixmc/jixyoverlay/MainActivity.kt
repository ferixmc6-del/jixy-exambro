package com.ferixmc.jixyoverlay

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import kotlinx.coroutines.delay

private val Ink = Color(0xFF0F0F0F)
private val Panel = Color(0xFF1E1E1E)
private val Cyan = Color(0xFF00E5FF)
private val Muted = Color(0xFF9BA4A8)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { JixysTheme { SetupScreen() } }
    }

    @Composable
    private fun SetupScreen() {
        var overlayGranted by remember { mutableStateOf(Settings.canDrawOverlays(this)) }
        var accessibilityEnabled by remember { mutableStateOf(isAccessibilityEnabled()) }
        var mediaGranted by remember { mutableStateOf(hasMediaPermission()) }
        var apiConfigured by remember { mutableStateOf(BuildConfig.GROQ_API_KEY.isNotBlank()) }
        LaunchedEffect(Unit) {
            while (true) {
                overlayGranted = Settings.canDrawOverlays(this@MainActivity)
                accessibilityEnabled = isAccessibilityEnabled()
                mediaGranted = hasMediaPermission()
                apiConfigured = BuildConfig.GROQ_API_KEY.isNotBlank()
                delay(900)
            }
        }

        Surface(Modifier.fillMaxSize(), color = Ink) {
            Column(
                modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 22.dp, vertical = 26.dp),
                verticalArrangement = Arrangement.spacedBy(18.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(13.dp)) {
                    Box(Modifier.size(54.dp).background(Cyan.copy(alpha = .12f), CircleShape), contentAlignment = Alignment.Center) {
                        Text("J", color = Cyan, fontSize = 28.sp, fontWeight = FontWeight.Black)
                    }
                    Column {
                        Text("Jixys Overlay", color = Color.White, fontSize = 26.sp, fontWeight = FontWeight.Bold)
                        Text("AI yang mengambang, tetap di tanganmu.", color = Muted, fontSize = 13.sp)
                    }
                }

                Card(colors = CardDefaults.cardColors(containerColor = Panel), shape = RoundedCornerShape(24.dp)) {
                    Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            IconLabel("✦", Cyan, "READY WHEN YOU ARE")
                        }
                        Text("Satu bubble.\nLebih banyak konteks.", color = Color.White, fontSize = 25.sp, fontWeight = FontWeight.SemiBold, lineHeight = 31.sp)
                        Text("Tanya JixyGPT, terjemahkan teks layar, atau kirim cuplikan ke AI tanpa berpindah aplikasi.", color = Muted, fontSize = 14.sp, lineHeight = 21.sp)
                    }
                }

                Text("Persiapan perangkat", color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
                PermissionRow("Tampil di atas aplikasi lain", "Untuk menempatkan bubble di layar.", "▣", overlayGranted) {
                    if (!overlayGranted) startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")))
                }
                PermissionRow("Layanan aksesibilitas", "Meminta screenshot saat kamu memilih Crop AI atau Translate.", "A", accessibilityEnabled) {
                    startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
                }
                PermissionRow("Akses gambar", "Membaca screenshot tersimpan agar dapat dipotong.", "⌕", mediaGranted) {
                    requestMediaPermission()
                }
                PermissionRow("Groq API", "Kunci dibaca saat build dari local.properties atau environment.", "✦", apiConfigured) {
                    if (!apiConfigured) Toast.makeText(this@MainActivity, "Tambahkan GROQ_API_KEY ke local.properties atau environment lalu build ulang.", Toast.LENGTH_LONG).show()
                }

                Button(
                    onClick = { startOverlayIfReady(overlayGranted, accessibilityEnabled, mediaGranted) },
                    modifier = Modifier.fillMaxWidth().height(56.dp),
                    shape = RoundedCornerShape(18.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Cyan, contentColor = Ink)
                ) {
                    Text("Aktifkan Jixy Bubble", fontSize = 16.sp, fontWeight = FontWeight.Bold)
                }
                Text("Privasi: prompt dan gambar yang kamu kirim diproses oleh Groq menggunakan model Qwen dengan kemampuan vision. Jangan kirim informasi rahasia.", color = Muted, fontSize = 12.sp, lineHeight = 18.sp)
                Text("Screenshot menggunakan aksi sistem Accessibility (tanpa MediaProjection). Ketersediaan gambar di Galeri bergantung pada perangkat dan versi Android.", color = Muted, fontSize = 12.sp, lineHeight = 18.sp)
                Spacer(Modifier.height(10.dp))
            }
        }
    }

    @Composable
    private fun IconLabel(icon: String, tint: Color, text: String) {
        Text(icon, color = tint, fontSize = 17.sp, fontWeight = FontWeight.Bold)
        Text(text, color = tint, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.2.sp)
    }

    @Composable
    private fun PermissionRow(title: String, subtitle: String, icon: String, granted: Boolean, onClick: () -> Unit) {
        val scale by animateFloatAsState(if (granted) 1f else .985f, spring(dampingRatio = .68f, stiffness = 420f), label = "permission-card")
        Card(onClick = onClick, modifier = Modifier.fillMaxWidth().scale(scale), shape = RoundedCornerShape(18.dp), colors = CardDefaults.cardColors(containerColor = Panel)) {
            Row(Modifier.fillMaxWidth().padding(15.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(13.dp)) {
                Box(Modifier.size(42.dp).background(Cyan.copy(alpha = .1f), RoundedCornerShape(14.dp)), contentAlignment = Alignment.Center) {
                    Text(icon, color = Cyan, fontSize = 19.sp, fontWeight = FontWeight.Bold)
                }
                Column(Modifier.weight(1f)) {
                    Text(title, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                    Text(subtitle, color = Muted, fontSize = 11.sp, lineHeight = 16.sp)
                }
                Text(if (granted) "✓" else "!", color = if (granted) Cyan else Color(0xFFFFC56D), fontSize = 19.sp, fontWeight = FontWeight.Bold)
            }
        }
    }

    private fun isAccessibilityEnabled(): Boolean {
        val expected = "$packageName/${com.ferixmc.jixyoverlay.accessibility.ScreenshotAccessibilityService::class.java.name}"
        val enabled = Settings.Secure.getString(contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES).orEmpty()
        return enabled.split(':').any { it.equals(expected, ignoreCase = true) }
    }

    private fun hasMediaPermission(): Boolean = when {
        Build.VERSION.SDK_INT >= 34 ->
            ContextCompat.checkSelfPermission(this, Manifest.permission.READ_MEDIA_IMAGES) == android.content.pm.PackageManager.PERMISSION_GRANTED ||
                ContextCompat.checkSelfPermission(this, Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED) == android.content.pm.PackageManager.PERMISSION_GRANTED
        Build.VERSION.SDK_INT >= 33 -> ContextCompat.checkSelfPermission(this, Manifest.permission.READ_MEDIA_IMAGES) == android.content.pm.PackageManager.PERMISSION_GRANTED
        else -> ContextCompat.checkSelfPermission(this, Manifest.permission.READ_EXTERNAL_STORAGE) == android.content.pm.PackageManager.PERMISSION_GRANTED
    }

    private fun requestMediaPermission() {
        val permissions = when {
            Build.VERSION.SDK_INT >= 34 -> arrayOf(Manifest.permission.READ_MEDIA_IMAGES, Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED)
            Build.VERSION.SDK_INT >= 33 -> arrayOf(Manifest.permission.READ_MEDIA_IMAGES)
            else -> arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE)
        }
        requestPermissions(permissions, 31)
    }

    private fun startOverlayIfReady(overlay: Boolean, accessibility: Boolean, media: Boolean) {
        if (!overlay) {
            Toast.makeText(this, "Izinkan tampil di atas aplikasi lain terlebih dahulu.", Toast.LENGTH_LONG).show()
            startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")))
            return
        }
        if (!accessibility) {
            Toast.makeText(this, "Aktifkan layanan Jixys di Pengaturan Aksesibilitas.", Toast.LENGTH_LONG).show()
            startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
            return
        }
        if (!media) requestMediaPermission()
        val service = Intent(this, com.ferixmc.jixyoverlay.overlay.OverlayService::class.java)
        ContextCompat.startForegroundService(this, service)
        Toast.makeText(this, "Jixy Bubble aktif. Seret untuk memindahkan.", Toast.LENGTH_SHORT).show()
    }
}

@Composable
private fun JixysTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = darkColorScheme(background = Ink, surface = Panel, primary = Cyan, onPrimary = Ink, onBackground = Color.White, onSurface = Color.White), content = content)
}
