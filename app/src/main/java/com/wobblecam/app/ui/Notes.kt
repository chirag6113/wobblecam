package com.wobblecam.app.ui

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.RequestPermission
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Science
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.core.app.ActivityCompat
import androidx.activity.compose.LocalActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.wobblecam.app.Store
import com.wobblecam.app.filterById
import com.wobblecam.app.notify.Reminders
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Turns messages on, asking the phone for permission first when it has to. [done] gets whether they are on now. */
@Composable private fun rememberTurnOn(reminders: Reminders, done: (Boolean) -> Unit): () -> Unit {
    val context = LocalContext.current; val activity = LocalActivity.current
    val ask = rememberLauncherForActivityResult(RequestPermission()) { yes ->
        reminders.turn(true)
        // Refused for good, or switched off for the whole app: only the phone's own settings can change that.
        if (!yes && activity != null && !ActivityCompat.shouldShowRequestPermissionRationale(activity, Manifest.permission.POST_NOTIFICATIONS) && reminders.refused) openPhoneSettings(activity)
        if (!yes) reminders.refused = true
        done(reminders.on)
    }
    return {
        reminders.turn(true)
        if (!reminders.on) { if (Build.VERSION.SDK_INT >= 33) ask.launch(Manifest.permission.POST_NOTIFICATIONS) else (context as? Activity)?.let(::openPhoneSettings) } else done(true)
    }
}

private fun openPhoneSettings(activity: Activity) =
    activity.startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, activity.packageName))

/** Asked once, on the home page, after someone has made their first video. */
@Composable fun NotesInvite(reminders: Reminders, store: Store) {
    var open by remember { mutableStateOf(!reminders.asked && store.videos().isNotEmpty()) }
    val turnOn = rememberTurnOn(reminders) { open = false }
    if (!open) return
    val no = { reminders.asked = true; open = false }
    Dialog(no) {
        Surface(Modifier.widthIn(max = 400.dp), RoundedCornerShape(32.dp), Color.White) {
            Column(Modifier.verticalScroll(rememberScrollState()).padding(bottom = 16.dp)) {
                Box(Modifier.fillMaxWidth().height(if (LocalWin.current.short) 130.dp else 200.dp).background(Sun).clipToBounds(), Alignment.TopCenter) { FilterArt(filterById("pengu"), Modifier.requiredSize(270.dp).offset(y = if (LocalWin.current.short) 40.dp else 18.dp)) }
                Text("Want a message a day?", Modifier.padding(24.dp, 22.dp, 24.dp, 8.dp), style = display(29))
                Text("Each day a different character sends you one fun idea to film. You can turn it off in Settings.", Modifier.padding(horizontal = 24.dp), color = Mist, fontSize = 16.sp, lineHeight = 23.sp)
                BigButton("Yes, please", Modifier.fillMaxWidth().padding(20.dp, 22.dp, 20.dp, 4.dp), onClick = turnOn)
                BigButton("Not now", Modifier.fillMaxWidth().padding(horizontal = 20.dp), Color.White, Ink, onClick = no)
            }
        }
    }
}

@Composable fun NotesSettings(reminders: Reminders) {
    val context = LocalContext.current; val scope = rememberCoroutineScope()
    var on by remember { mutableStateOf(reminders.on) }
    var busy by remember { mutableStateOf(false) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { on = reminders.on }
    val turnOn = rememberTurnOn(reminders) { on = it }
    val flip = { if (on) { reminders.turn(false); on = false } else turnOn() }
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(Sun).toggleable(on, role = Role.Switch) { flip() }.heightIn(min = 124.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f).padding(20.dp, 16.dp, 0.dp, 16.dp)) {
            Text("Character messages", style = display(22))
            Text("One fun idea a day, in the evening", Modifier.padding(top = 4.dp, bottom = 10.dp), fontSize = 15.sp, lineHeight = 20.sp)
            Switch(on, null, colors = SwitchDefaults.colors(checkedTrackColor = Ink, checkedThumbColor = Color.White, uncheckedTrackColor = Color.Transparent, uncheckedBorderColor = Ink, uncheckedThumbColor = Ink))
        }
        FilterArt(filterById("pengu"), Modifier.align(Alignment.Bottom).size(124.dp))
    }
    // The test version can show the next one straight away.
    if (on && context.packageName.endsWith(".dev")) Group("Test version only") { SettingRow(Icons.Rounded.Science, if (busy) "Drawing…" else "Send one now", "Shows the next message") {
        if (!busy) { busy = true; scope.launch { withContext(Dispatchers.Default) { runCatching { reminders.show() } }; busy = false } }
    } }
}
