package com.wobblecam.app.ui

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import android.text.format.Formatter
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.Icon
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.wobblecam.app.Store
import com.wobblecam.app.isPhoto
import com.wobblecam.app.notify.Reminders

@Composable fun SettingsScreen(reminders: Reminders, store: Store, onBack: () -> Unit, onVideos: () -> Unit, onIntro: () -> Unit) {
    val context = LocalContext.current
    fun has(p: String) = ContextCompat.checkSelfPermission(context, p) == PackageManager.PERMISSION_GRANTED
    var camera by remember { mutableStateOf(has(Manifest.permission.CAMERA)) }; var mic by remember { mutableStateOf(has(Manifest.permission.RECORD_AUDIO)) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { camera = has(Manifest.permission.CAMERA); mic = has(Manifest.permission.RECORD_AUDIO) }
    val phone = { context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null))) }
    val kept = remember { store.videos() }; var sharp by remember { mutableStateOf(store.sharp) }
    Column(Modifier.fillMaxSize().background(Color.White).safeDrawingPadding(), horizontalAlignment = Alignment.CenterHorizontally) {
        Column(Modifier.widthIn(max = 640.dp).fillMaxHeight()) {
            TopBar("Settings", onBack)
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(20.dp, 4.dp, 20.dp, 28.dp)) {
                NotesSettings(reminders)
                Group("What WobbleCam may use") {
                    SettingRow(Icons.Rounded.PhotoCamera, "Camera", if (camera) "Allowed" else "Off. Tap to allow it", onClick = phone)
                    SettingRow(Icons.Rounded.Mic, "Microphone", if (mic) "Allowed" else "Off. Videos have no voice", onClick = phone)
                }
                if (store.sharpPossible) Group("Video quality") {
                    for ((best, name, about) in listOf(Triple(true, "Best, 1080p", "Sharpest. About 120 MB a minute"), Triple(false, "Light, 720p", "For slower phones. About 60 MB a minute")))
                        Row(Modifier.fillMaxWidth().selectable(sharp == best, role = Role.RadioButton) { sharp = best; store.sharp = best }.heightIn(min = 68.dp).padding(18.dp, 12.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) { Text(name, fontWeight = FontWeight.Bold, fontSize = 16.sp); Text(about, color = Mist, fontSize = 14.sp) }
                            RadioButton(sharp == best, null)
                        }
                }
                Group("On this phone") {
                    val photos = kept.count { it.isPhoto }; val videos = kept.size - photos
                    SettingRow(Icons.Rounded.VideoLibrary, "My videos", if (kept.isEmpty()) "Nothing saved yet" else listOfNotNull("$videos ${if (videos == 1) "video" else "videos"}".takeIf { videos > 0 }, "$photos ${if (photos == 1) "photo" else "photos"}".takeIf { photos > 0 }).joinToString(" and ") + ", " + Formatter.formatShortFileSize(context, kept.sumOf { it.length() }), onClick = onVideos)
                    SettingRow(Icons.Rounded.Replay, "Welcome pages", "See them again", onClick = onIntro)
                }
                Text("Your face is only tracked on this phone, and videos stay here until you share them.", Modifier.padding(4.dp, 24.dp, 4.dp, 10.dp), color = Mist, fontSize = 15.sp, lineHeight = 22.sp)
                Text("Version ${context.packageManager.getPackageInfo(context.packageName, 0).versionName}", Modifier.padding(horizontal = 4.dp), color = Mist, fontSize = 14.sp)
            }
        }
    }
}

@Composable fun Group(title: String, rows: @Composable ColumnScope.() -> Unit) {
    Text(title, Modifier.padding(4.dp, 28.dp, 4.dp, 10.dp), style = display(20))
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(Fog).padding(vertical = 4.dp), content = rows)
}

@Composable fun SettingRow(icon: ImageVector, text: String, sub: String, onClick: () -> Unit) =
    Row(Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onClick).heightIn(min = 68.dp).padding(18.dp, 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, Modifier.size(26.dp), tint = Ink); Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f)) { Text(text, fontWeight = FontWeight.Bold, fontSize = 16.sp); Text(sub, color = Mist, fontSize = 14.sp) }
        Icon(Icons.Rounded.ChevronRight, null, tint = Mist)
    }
