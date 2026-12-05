package org.mindenit.glidephone

import android.content.Context
import android.content.Intent
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.KeyboardArrowUp
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.core.content.edit
import org.mindenit.glidephone.ui.theme.ButtonShape
import org.mindenit.glidephone.ui.theme.LocalGlideColors
import org.json.JSONObject

/** pref_bigscreen_*: which TV remote buttons are shown. */
internal class BigscreenSettings(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("mousepad", Context.MODE_PRIVATE)
    var showBack: Boolean
        get() = prefs.getBoolean("pref_bigscreen_show_back", true)
        set(v) = prefs.edit { putBoolean("pref_bigscreen_show_back", v) }
    var showHome: Boolean
        get() = prefs.getBoolean("pref_bigscreen_show_home", true)
        set(v) = prefs.edit { putBoolean("pref_bigscreen_show_home", v) }
    var showClose: Boolean
        get() = prefs.getBoolean("pref_bigscreen_show_close", true)
        set(v) = prefs.edit { putBoolean("pref_bigscreen_show_close", v) }
    /** pref_bigscreen_hide_mouse_input: a TV only gets the remote, no touchpad. */
    var hideMouseInput: Boolean
        get() = prefs.getBoolean("pref_bigscreen_hide_mouse_input", false)
        set(v) = prefs.edit { putBoolean("pref_bigscreen_hide_mouse_input", v) }
}

private fun mousepad(body: JSONObject) = JSONObject().put("id", System.currentTimeMillis())
    .put("type", ProtocolPackets.TYPE_MOUSEPAD_REQUEST).put("body", body).toString() + "\n"

/** BigscreenActivity: a D-pad remote for TVs (e.g. Plasma Bigscreen). */
@Composable
internal fun TvRemote(connector: PairingConnector?, deviceId: String?) {
    val context = LocalContext.current
    val settings = remember { BigscreenSettings(context) }
    fun send(body: JSONObject) { connector?.sendPacketTo(deviceId, mousepad(body)) }
    fun key(code: Int) = send(JSONObject().put("specialKey", code))
    val speech = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()?.let { connector?.sendType(it, deviceId) }
    }
    val canListen = remember { SpeechRecognizer.isRecognitionAvailable(context) }

    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        // D-pad: arrows around a round OK key on one card-coloured disc.
        Box(
            Modifier.size(280.dp)
                .background(LocalGlideColors.current.card, CircleShape)
                .border(1.dp, LocalGlideColors.current.cardBorder, CircleShape)
        ) {
            RemoteButton(Icons.Outlined.KeyboardArrowUp, "Вгору", Modifier.align(Alignment.TopCenter).padding(top = 10.dp)) { key(ProtocolPackets.KEY_UP) }
            RemoteButton(Icons.Outlined.KeyboardArrowDown, "Вниз", Modifier.align(Alignment.BottomCenter).padding(bottom = 10.dp)) { key(ProtocolPackets.KEY_DOWN) }
            RemoteButton(Icons.AutoMirrored.Outlined.KeyboardArrowLeft, "Ліворуч", Modifier.align(Alignment.CenterStart).padding(start = 10.dp)) { key(ProtocolPackets.KEY_LEFT) }
            RemoteButton(Icons.AutoMirrored.Outlined.KeyboardArrowRight, "Праворуч", Modifier.align(Alignment.CenterEnd).padding(end = 10.dp)) { key(ProtocolPackets.KEY_RIGHT) }
            Button(onClick = { key(ProtocolPackets.KEY_ENTER) }, Modifier.align(Alignment.Center).size(112.dp), shape = CircleShape) {
                Text("OK", fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
            }
        }
        Spacer(Modifier.height(20.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (settings.showBack) LabeledKey(Icons.AutoMirrored.Outlined.ArrowBack, "Назад") { key(ProtocolPackets.KEY_ESCAPE) }
            // HACK from KDE Connect: "super" too, for desktops without super as a special key.
            if (settings.showHome) LabeledKey(Icons.Outlined.Home, "Додому") {
                send(JSONObject().put("super", true).put("specialKey", ProtocolPackets.KEY_SUPER))
            }
            if (settings.showClose) LabeledKey(Icons.Outlined.Close, "Закрити") {
                send(JSONObject().put("alt", true).put("specialKey", KEY_F4))
            }
        }
        if (canListen) {
            Spacer(Modifier.height(12.dp))
            FilledTonalButton(
                onClick = {
                    speech.launch(Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                        .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                        .putExtra(RecognizerIntent.EXTRA_PROMPT, "Говоріть — текст надрукується на ТБ"))
                },
                modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp),
                shape = ButtonShape
            ) {
                Icon(Icons.Outlined.Mic, null)
                Spacer(Modifier.width(8.dp))
                Text("Голосове введення")
            }
            Spacer(Modifier.height(6.dp))
            Caption("Говоріть — текст надрукується на ТБ")
        }
    }
}

@Composable
internal fun BigscreenSettingsSection() {
    val context = LocalContext.current
    val settings = remember { BigscreenSettings(context) }
    var version by remember { mutableIntStateOf(0) }
    version
    Group {
        SwitchRow("Кнопка «Назад»", null, settings.showBack) { settings.showBack = it; version++ }
        SwitchRow("Кнопка «Додому»", null, settings.showHome) { settings.showHome = it; version++ }
        SwitchRow("Кнопка «Закрити»", null, settings.showClose) { settings.showClose = it; version++ }
        SwitchRow("Лише пульт для ТБ", null, settings.hideMouseInput) { settings.hideMouseInput = it; version++ }
    }
}

@Composable
private fun RemoteButton(icon: ImageVector, label: String, modifier: Modifier, onClick: () -> Unit) {
    IconButton(onClick = onClick, modifier = modifier.size(48.dp)) { Icon(icon, label) }
}

@Composable
private fun RowScope.LabeledKey(icon: ImageVector, label: String, onClick: () -> Unit) {
    FilledTonalButton(
        onClick = onClick,
        modifier = Modifier.weight(1f).heightIn(min = 64.dp),
        shape = ButtonShape,
        contentPadding = PaddingValues(4.dp),
        colors = ButtonDefaults.filledTonalButtonColors(containerColor = LocalGlideColors.current.fill, contentColor = MaterialTheme.colorScheme.onSurface)
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(icon, null)
            Text(label, style = MaterialTheme.typography.bodyMedium)
        }
    }
}

private const val KEY_F4 = 24
