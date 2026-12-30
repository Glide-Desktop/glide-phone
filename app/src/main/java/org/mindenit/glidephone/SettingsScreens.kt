package org.mindenit.glidephone

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.outlined.VolumeUp
import androidx.compose.material.icons.outlined.Bolt
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.FlashlightOn
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Screenshot
import androidx.compose.material.icons.outlined.Vibration
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Keyboard
import androidx.compose.material.icons.outlined.Lan
import androidx.compose.material.icons.outlined.Mouse
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Wifi
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import org.mindenit.glidephone.ui.theme.ButtonShape

/** Custom device addresses and trusted networks (KDE Connect CustomDevices / TrustedNetworks). */
@Composable
internal fun NetworkDetail(connector: PairingConnector?) {
    val context = LocalContext.current
    val settings = remember { NetworkSettings(context) }
    var custom by remember { mutableStateOf(settings.customDevices) }
    var trusted by remember { mutableStateOf(settings.trustedNetworks) }
    var allAllowed by remember { mutableStateOf(settings.allNetworksAllowed) }
    var hasPermission by remember { mutableStateOf(settings.hasSsidPermission) }
    var draft by rememberSaveable { mutableStateOf("") }
    val locationPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        hasPermission = settings.hasSsidPermission
        allAllowed = settings.allNetworksAllowed
    }
    fun changed() = connector?.refreshAdvertise()

    Body("Додайте комп’ютери за адресою, якщо їх не видно автоматично (наприклад, через VPN чи іншу підмережу).")
    Spacer(Modifier.height(16.dp))
    MicroLabel("Пристрої за адресою")
    Spacer(Modifier.height(8.dp))
    if (custom.isNotEmpty()) {
        Group {
            custom.forEach { host ->
                AddressRow(Icons.Outlined.Lan, host) {
                    custom = custom - host
                    settings.customDevices = custom
                    changed()
                }
            }
        }
        Spacer(Modifier.height(8.dp))
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        OutlinedTextField(
            value = draft,
            onValueChange = { draft = it.trim() },
            label = { Text("IP-адреса або ім’я хоста") },
            singleLine = true,
            isError = draft.isNotEmpty() && !NetworkSettings.isValidHost(draft),
            modifier = Modifier.weight(1f)
        )
        Spacer(Modifier.width(8.dp))
        Button(
            shape = ButtonShape,
            modifier = Modifier.heightIn(min = 48.dp),
            onClick = {
                custom = (custom + draft).distinct()
                settings.customDevices = custom
                draft = ""
                changed()
            },
            enabled = NetworkSettings.isValidHost(draft)
        ) { Text("Додати") }
    }

    GroupLabel("Довірені мережі")
    Body("Поза довіреними мережами телефон не оголошує себе й приймає лише вже сполучені пристрої.")
    Spacer(Modifier.height(8.dp))
    Group {
      ListRow(null, "Дозволити всі мережі") {
        Switch(
            checked = allAllowed,
            onCheckedChange = { value ->
                if (!value && !hasPermission) {
                    locationPermission.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
                } else {
                    settings.allNetworksAllowed = value
                    allAllowed = settings.allNetworksAllowed
                    changed()
                }
            },
            modifier = Modifier.semantics { contentDescription = "Дозволити всі мережі" }
        )
      }
      if (!allAllowed) {
        trusted.forEach { ssid ->
            AddressRow(Icons.Outlined.Wifi, ssid.trim('"')) {
                trusted = trusted - ssid
                settings.trustedNetworks = trusted
                changed()
            }
        }
      }
    }
    if (!allAllowed) {
        Spacer(Modifier.height(8.dp))
        val current = settings.currentSsid()
        if (current != null && current !in trusted) {
            OutlineButton("Додати поточну мережу ${current.trim('"')}", {
                trusted = trusted + current
                settings.trustedNetworks = trusted
                changed()
            }, Modifier.fillMaxWidth())
        } else if (current == null) {
            Caption("Поточну мережу Wi-Fi не визначено.", Modifier.padding(horizontal = 4.dp))
        }
    }
}

@Composable
private fun AddressRow(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, onRemove: () -> Unit) {
    ListRow(icon, label, tone = Tone.NEUTRAL, singleLineTitle = true) {
        IconButton(onClick = onRemove) { Icon(Icons.Outlined.Delete, "Видалити $label") }
    }
}

/** Per-device plugin switches (KDE Connect's device plugin settings). */
@Composable
internal fun DevicePluginsDetail(connector: PairingConnector?, deviceId: String?) {
    if (connector == null || deviceId == null) {
        NotConnectedNotice(connector)
        return
    }
    Body("Оберіть, які функції доступні цьому пристрою. Налаштування зберігаються окремо для кожного пристрою.")
    Spacer(Modifier.height(16.dp))
    Group {
        DevicePlugin.entries.forEach { plugin ->
            var enabled by remember(deviceId, plugin) { mutableStateOf(connector.isPluginEnabled(deviceId, plugin)) }
            SwitchRow(plugin.title, plugin.description, enabled) { connector.setPluginEnabled(deviceId, plugin, it); enabled = it }
        }
    }
}

/** Enable the accessibility service / IME that let a computer control the phone. */
@Composable
internal fun PhoneControlDetail(connector: PairingConnector? = null, deviceId: String? = null) {
    val context = LocalContext.current
    val prefs = remember { SetupPreferences(context) }
    val refresh = resumeTicks() // re-read service state after returning from system settings
    val accessibilityOn = GlideAccessibilityService.instance != null
    val imeEnabled = remember(refresh) {
        context.getSystemService(android.view.inputmethod.InputMethodManager::class.java)
            ?.enabledInputMethodList?.any { it.packageName == context.packageName } == true
    }
    var editingOnly by remember { mutableStateOf(prefs.remoteKeyboardEditingOnly) }

    Body("Дозвольте підключеному комп’ютеру рухати вказівник, натискати й друкувати на цьому телефоні.")
    Spacer(Modifier.height(16.dp))
    GroupLabel("Введення")
    Group {
        ServiceRow(Icons.Outlined.Mouse, "Миша й жести", "Спеціальні можливості", accessibilityOn) {
            context.startActivity(android.content.Intent(android.provider.Settings.ACTION_ACCESSIBILITY_SETTINGS)
                .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK))
        }
        ServiceRow(Icons.Outlined.Keyboard, "Клавіатура Glide Phone", "Метод введення", imeEnabled) {
            context.startActivity(android.content.Intent(android.provider.Settings.ACTION_INPUT_METHOD_SETTINGS)
                .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK))
        }
        SwitchRow("Лише під час редагування", "Клавіатура Glide Phone друкує, тільки коли вона відкрита", editingOnly) {
            prefs.remoteKeyboardEditingOnly = it
            editingOnly = it
            RemoteInput.keyboardAvailabilityChanged(context)
        }
    }
    GroupLabel("Дії телефону для комп’ютера")
    PhoneActionsGrid()
    if ((SftpSupport.supported && !SftpSupport.nativeFs) || android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.R) {
        GroupLabel("Файли телефону")
    }
    if (SftpSupport.supported && !SftpSupport.nativeFs) {
        SftpFoldersSection(connector, deviceId)
    }
    if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.R) {
        Group {
            ServiceRow(Icons.Outlined.Folder, "Файли телефону для комп’ютера (SFTP)", "Доступ до всіх файлів",
                remember(refresh) { SftpSupport.hasStorageAccess() }) {
                context.startActivity(android.content.Intent(android.provider.Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
                    android.net.Uri.parse("package:${context.packageName}")).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK))
            }
        }
    }
}

/** Counts ON_RESUME, so state read from the system is re-read after its settings screens. */
@Composable
internal fun resumeTicks(): Int {
    var ticks by remember { mutableIntStateOf(0) }
    val lifecycle = androidx.lifecycle.compose.LocalLifecycleOwner.current
    DisposableEffect(lifecycle) {
        val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
            if (event == androidx.lifecycle.Lifecycle.Event.ON_RESUME) ticks++
        }
        lifecycle.lifecycle.addObserver(observer)
        onDispose { lifecycle.lifecycle.removeObserver(observer) }
    }
    return ticks
}

/** The actions [PhoneActions] offers the computer; tapping one runs it here to try it. */
@Composable
private fun PhoneActionsGrid() {
    val context = LocalContext.current
    val tiles = PhoneActions.keys.map { key ->
        val (icon, label) = when (key) {
            "lock" -> Icons.Outlined.Lock to "Заблокувати"
            "screenshot" -> Icons.Outlined.Screenshot to "Знімок екрана"
            "notifications" -> Icons.Outlined.Notifications to "Сповіщення"
            "torch" -> Icons.Outlined.FlashlightOn to "Ліхтарик"
            "vibrate" -> Icons.Outlined.Vibration to "Вібрація"
            "sound" -> Icons.AutoMirrored.Outlined.VolumeUp to "Звук дзвінка"
            else -> Icons.Outlined.Bolt to key
        }
        Triple(icon, label) {
            if (!PhoneActions.run(context, key)) {
                val why = if (key in setOf("lock", "screenshot", "notifications")) "Увімкніть «Миша й жести» в спеціальних можливостях"
                    else "Телефон не підтримує цю дію"
                android.widget.Toast.makeText(context, why, android.widget.Toast.LENGTH_SHORT).show()
            }
        }
    }
    TileGrid(3, tiles)
    Spacer(Modifier.height(8.dp))
    Caption("Комп’ютер бачить ці дії як команди телефону. Торкніться, щоб спробувати тут.", Modifier.padding(horizontal = 4.dp))
}

/** Launcher apps other than this one (label by package), the list notifications are chosen from. */
internal suspend fun launcherApps(context: android.content.Context): List<Pair<String, String>> =
    kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
        val pm = context.packageManager
        val launcher = android.content.Intent(android.content.Intent.ACTION_MAIN).addCategory(android.content.Intent.CATEGORY_LAUNCHER)
        @Suppress("DEPRECATION")
        pm.queryIntentActivities(launcher, 0)
            .map { it.activityInfo.packageName to it.loadLabel(pm).toString() }
            .distinctBy { it.first }
            .filter { it.first != context.packageName }
            .sortedBy { it.second.lowercase() }
    }

/** Everything the computer receives from the phone, in one place (Sharing in the design). */
@Composable
internal fun SharingDetail(
    connector: PairingConnector,
    selectedFeatures: Set<String>,
    onFeatureChange: (String, Boolean) -> Unit,
    onDetail: (Detail) -> Unit,
    onAdvanced: () -> Unit
) {
    val context = LocalContext.current
    val prefs = remember { SetupPreferences(context) }
    val filter = remember { NotificationFilter(context) }
    val apps by produceState(initialValue = emptyList<Pair<String, String>>()) { value = launcherApps(context) }
    var locked by remember { mutableStateOf(filter.alertOnlyWhenLocked) }
    var skipSensitive by remember { mutableStateOf(prefs.skipSensitiveClipboard) }
    val refresh = resumeTicks()
    val telephony = remember(refresh) {
        androidx.core.content.ContextCompat.checkSelfPermission(context, Manifest.permission.READ_PHONE_STATE) ==
            android.content.pm.PackageManager.PERMISSION_GRANTED
    }
    LaunchedEffect(telephony) { if (telephony) connector.refreshTelephony() }

    GroupLabel("Сповіщення")
    Group {
        SwitchRow("Надсилати сповіщення", "Відповіді й дії працюють з комп’ютера", FeatureId.NOTIFICATIONS.key in selectedFeatures) {
            onFeatureChange(FeatureId.NOTIFICATIONS.key, it)
        }
        val enabled = apps.count { filter.isEnabled(it.first) }
        ListRow(null, "Програми", if (apps.isEmpty()) "Пошук і вибір" else "$enabled з ${apps.size} · пошук і вибір",
            onClick = { onDetail(Detail.NOTIFICATIONS) }) {
            Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, null, tint = org.mindenit.glidephone.ui.theme.LocalGlideColors.current.fgMuted)
        }
        SwitchRow("Лише коли телефон заблоковано", "Інакше сповіщення надходять без звуку", locked) {
            filter.alertOnlyWhenLocked = it; locked = it
        }
    }
    GroupLabel("Буфер і знімки")
    Group {
        SwitchRow("Не надсилати паролі", "Пропускати вміст, позначений як конфіденційний", skipSensitive) {
            prefs.skipSensitiveClipboard = it; skipSensitive = it
        }
        ScreenshotsRow()
    }
    GroupLabel("Телефон і контакти")
    Group {
        ListRow(null, "Дзвінки та SMS", if (telephony) "Доступ надано" else "Потрібен дозвіл Android",
            tone = if (telephony) Tone.OK else Tone.WARN) {
            if (!telephony) SmallButton("Дозволити", tonal = true, onClick = onAdvanced)
        }
        if (PhoneDialer.hasTelephony(context)) CallsFromComputerRow(connector)
    }
    Spacer(Modifier.height(8.dp))
    SyncPrivacySection()
}

@Composable
private fun ServiceRow(icon: androidx.compose.ui.graphics.vector.ImageVector, title: String, kind: String, enabled: Boolean, onOpen: () -> Unit) {
    ListRow(icon, title, "$kind · " + if (enabled) "увімкнено" else "вимкнено", tone = if (enabled) Tone.OK else Tone.WARN) {
        SmallButton("Налаштувати", tonal = !enabled, onClick = onOpen)
    }
}

/** Per-app notification forwarding and privacy (KDE Connect NotificationFilterActivity). */
@Composable
internal fun NotificationFilterSection() {
    val context = LocalContext.current
    val filter = remember { NotificationFilter(context) }
    var version by remember { mutableStateOf(0) }
    var query by rememberSaveable { mutableStateOf("") }
    var expanded by rememberSaveable { mutableStateOf<String?>(null) }
    val apps by produceState(initialValue = emptyList<Pair<String, String>>()) { value = launcherApps(context) }
    version // recompose after changes
    var locked by remember { mutableStateOf(filter.alertOnlyWhenLocked) }
    Group {
        SwitchRow("Сповіщати лише коли телефон заблоковано", "Інакше сповіщення надходять без звуку", locked) {
            filter.alertOnlyWhenLocked = it; locked = it
        }
        val counter = if (apps.isEmpty()) "" else " · ${apps.count { filter.isEnabled(it.first) }} з ${apps.size}"
        SwitchRow("Усі програми", "Надсилати сповіщення з усіх програм$counter", filter.allEnabled) {
            filter.allEnabled = it; version++
        }
    }
    Spacer(Modifier.height(12.dp))
    OutlinedTextField(query, { query = it }, Modifier.fillMaxWidth(), singleLine = true, label = { Text("Пошук програми") },
        leadingIcon = { Icon(Icons.Outlined.Search, null) })
    Spacer(Modifier.height(8.dp))
    val shown = apps.filter { query.isBlank() || it.second.contains(query, ignoreCase = true) || it.first.contains(query, ignoreCase = true) }
    if (shown.isEmpty()) return
    Group {
        shown.take(200).forEach { (pkg, label) ->
            ListRow(null, label, if (expanded == pkg) "Сховати параметри" else "Параметри приватності", singleLineTitle = true,
                onClick = { expanded = if (expanded == pkg) null else pkg }) {
                Switch(
                    checked = filter.isEnabled(pkg),
                    onCheckedChange = { filter.setEnabled(pkg, it); version++ },
                    modifier = Modifier.semantics { contentDescription = label }
                )
            }
            if (expanded == pkg) {
                SwitchRow("Приховати вміст", "Надсилати лише назву програми", filter.blocksContents(pkg)) {
                    filter.setBlocksContents(pkg, it); version++
                }
                SwitchRow("Не надсилати зображення", "Без значків і картинок", filter.blocksImages(pkg)) {
                    filter.setBlocksImages(pkg, it); version++
                }
            }
        }
    }
}

/** Contacts consent and numbers never announced on the computer. */
@Composable
internal fun SyncPrivacySection() {
    val context = LocalContext.current
    val prefs = remember { SetupPreferences(context) }
    var contacts by remember { mutableStateOf(prefs.contactsAccepted) }
    var asking by remember { mutableStateOf(false) }
    Group {
        SwitchRow("Передавати контакти", "Комп’ютер зможе бачити вашу адресну книгу", contacts) {
            if (it) asking = true else { prefs.contactsAccepted = false; contacts = false }
        }
    }
    if (asking) {
        AlertDialog(
            onDismissRequest = { asking = false },
            title = { Text("Поділитися контактами?") },
            text = { Text("Сполучені комп’ютери отримають копію всіх контактів цього телефону.") },
            confirmButton = { TextButton(onClick = { prefs.contactsAccepted = true; contacts = true; asking = false }) { Text("Дозволити") } },
            dismissButton = { TextButton(onClick = { asking = false }) { Text("Скасувати") } }
        )
    }
    GroupLabel("Заблоковані номери")
    Caption("Дзвінки з цих номерів не показуються на комп’ютері, по одному в рядку", Modifier.padding(horizontal = 4.dp))
    Spacer(Modifier.height(8.dp))
    var blocked by remember { mutableStateOf(TelephonyReporter.blockedNumbers(context).joinToString("\n")) }
    OutlinedTextField(
        blocked,
        { blocked = it; TelephonyReporter.setBlockedNumbers(context, it.lines()) },
        Modifier.fillMaxWidth(),
        minLines = 2,
        label = { Text("Номери") }
    )
}

@Composable
internal fun SwitchRow(title: String, subtitle: String?, checked: Boolean, onChange: (Boolean) -> Unit) {
    ListRow(null, title, subtitle) {
        Switch(checked = checked, onCheckedChange = onChange, modifier = Modifier.semantics { contentDescription = title })
    }
}

/** A row whose value is picked from a menu (Meridian list row with a trailing value). */
@Composable
internal fun ChoiceRow(title: String, options: Map<String, String>, selected: String, onSelect: (String) -> Unit) {
    var open by remember { mutableStateOf(false) }
    ListRow(null, title) {
        Box {
            SmallButton(options[selected] ?: selected) { open = true }
            DropdownMenu(open, { open = false }) {
                options.forEach { (key, label) ->
                    DropdownMenuItem(text = { Text(label) }, onClick = { onSelect(key); open = false })
                }
            }
        }
    }
}

/** A labelled slider as a list row. */
@Composable
internal fun SliderRow(label: String, value: Float, range: ClosedFloatingPointRange<Float>, onChange: (Float) -> Unit, onDone: () -> Unit = {}) {
    Column(Modifier.fillMaxWidth().rowSurface().padding(horizontal = 16.dp, vertical = 10.dp)) {
        Text(label, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
        Slider(value, onChange, onValueChangeFinished = onDone, valueRange = range, modifier = Modifier.semantics { contentDescription = label })
    }
}

/** MprisPlugin preferences: media notification and volume keys. */
@Composable
internal fun MediaNotificationSettings() {
    val context = LocalContext.current
    val prefs = remember { SetupPreferences(context) }
    var shown by remember { mutableStateOf(prefs.mprisNotification) }
    var volumeKeys by remember { mutableStateOf(prefs.mprisVolumeKeys) }
    var keepWatching by remember { mutableStateOf(prefs.mprisKeepWatching) }
    var seek by remember { mutableStateOf(prefs.mprisSeekMicros) }
    Group {
    SwitchRow("Сповіщення з керуванням", "Кнопки плеєра в шторці й на екрані блокування", shown) {
        prefs.mprisNotification = it; shown = it
        RemoteMediaNotification.update(context)
    }
    SwitchRow("Кнопки гучності телефона", "Змінюють гучність комп’ютера, поки показано сповіщення", volumeKeys) {
        prefs.mprisVolumeKeys = it; volumeKeys = it
        RemoteMediaNotification.update(context)
    }
    SwitchRow("Продовжувати перегляд на телефоні", "Коли відео з браузера зупиняється на комп’ютері", keepWatching) {
        prefs.mprisKeepWatching = it; keepWatching = it
    }
    val steps = listOf(10_000_000L, 20_000_000L, 30_000_000L, 60_000_000L, 120_000_000L)
    ChoiceRow("Крок перемотування", steps.associate { it.toString() to seekLabel(it) }, seek.toString()) {
        prefs.mprisSeekMicros = it.toLong(); seek = it.toLong()
    }
    }
}

/**
 * PresenterActivity volume keys: up = next slide, down = previous. Where the platform lets
 * a remote-volume MediaSession receive the keys with the screen off it is used, otherwise
 * the keys are taken while the screen is in front.
 */
@Composable
internal fun PresenterVolumeKeys(connector: PairingConnector?) {
    val context = LocalContext.current
    val prefs = remember { SetupPreferences(context) }
    var volumeKeys by remember { mutableStateOf(prefs.presenterVolumeKeys) }
    var sensitivity by remember { mutableStateOf(prefs.presenterSensitivity.toFloat()) }
    val offScreen = android.os.Build.VERSION.SDK_INT < 33 || android.os.Build.VERSION.SDK_INT >= 36
    DisposableEffect(volumeKeys, connector) {
        if (!volumeKeys || connector == null) return@DisposableEffect onDispose { }
        val session = if (offScreen) android.media.session.MediaSession(context, "GlidePresenter").apply {
            setPlaybackState(android.media.session.PlaybackState.Builder()
                .setState(android.media.session.PlaybackState.STATE_PLAYING, 0, 0f).build())
            setPlaybackToRemote(object : android.media.VolumeProvider(VOLUME_CONTROL_RELATIVE, 0, 0) {
                override fun onAdjustVolume(direction: Int) {
                    if (direction > 0) connector.sendPresenterSpecialKey(ProtocolPackets.KEY_NEXT_SLIDE)
                    else if (direction < 0) connector.sendPresenterSpecialKey(ProtocolPackets.KEY_PREV_SLIDE)
                }
            })
            isActive = true
        } else null
        if (session == null) {
            MainActivity.keyInterceptor = { event ->
                when (event.keyCode) {
                    android.view.KeyEvent.KEYCODE_VOLUME_UP -> {
                        if (event.action == android.view.KeyEvent.ACTION_UP) connector.sendPresenterSpecialKey(ProtocolPackets.KEY_NEXT_SLIDE)
                        true
                    }
                    android.view.KeyEvent.KEYCODE_VOLUME_DOWN -> {
                        if (event.action == android.view.KeyEvent.ACTION_UP) connector.sendPresenterSpecialKey(ProtocolPackets.KEY_PREV_SLIDE)
                        true
                    }
                    else -> false
                }
            }
        }
        onDispose {
            session?.let { it.isActive = false; it.release() }
            MainActivity.keyInterceptor = null
        }
    }
    Spacer(Modifier.height(12.dp))
    Group {
        SwitchRow("Кнопки гучності гортають слайди", if (offScreen) "Працює й з вимкненим екраном" else "Поки цей екран відкрито", volumeKeys) {
            prefs.presenterVolumeKeys = it; volumeKeys = it
        }
        SliderRow("Чутливість указки: ${sensitivity.toInt()}", sensitivity, 0f..100f, { sensitivity = it }) {
            prefs.presenterSensitivity = sensitivity.toInt()
        }
    }
}

private fun seekLabel(micros: Long): String {
    val seconds = micros / 1_000_000
    return if (seconds >= 60) "${seconds / 60} хв" else "$seconds с"
}

/** ShareSettingsFragment: where received files go and whether finishing alerts. */
@Composable
internal fun ShareSettingsSection() {
    val context = LocalContext.current
    val prefs = remember { SetupPreferences(context) }
    var destination by remember { mutableStateOf(prefs.shareDestination) }
    var alert by remember { mutableStateOf(prefs.shareAlert) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(uri,
                    android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION or android.content.Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
            }
            prefs.shareDestination = uri.toString()
            destination = uri.toString()
        }
    }
    val label = destination?.let { android.net.Uri.parse(it) }?.let { uri ->
        runCatching { android.provider.DocumentsContract.getTreeDocumentId(uri).substringAfter(':').ifEmpty { "/" } }.getOrNull()
    }
    Group {
    ListRow(null, "Власна папка для файлів", label?.let { "Папка: $it" } ?: "Файли зберігаються в «Завантаження»") {
        if (destination != null) SmallButton("Змінити") { picker.launch(null) }
        Switch(checked = destination != null, modifier = Modifier.semantics { contentDescription = "Власна папка для файлів" }, onCheckedChange = { on ->
        if (on) picker.launch(null) else {
            destination?.let { old ->
                runCatching {
                    context.contentResolver.releasePersistableUriPermission(android.net.Uri.parse(old),
                        android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION or android.content.Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
                }
            }
            prefs.shareDestination = null
            destination = null
        }
        })
    }
    SwitchRow("Звук після передавання", "Сповіщати звуком і вібрацією, коли файл отримано чи надіслано", alert) {
        prefs.shareAlert = it; alert = it
    }
    ScreenshotsRow()
    }
}

/** Glide-only: new screenshots go to the computer (asks for photo access first). */
@Composable
internal fun ScreenshotsRow() {
    val context = LocalContext.current
    val prefs = remember { SetupPreferences(context) }
    var screenshots by remember { mutableStateOf(prefs.sendScreenshots && ScreenshotSync.hasPermission(context)) }
    val askPhotos = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        prefs.sendScreenshots = granted
        screenshots = granted
        ScreenshotSync.apply(context)
    }
    SwitchRow("Надсилати знімки екрана", "Нові знімки екрана одразу йдуть на підключений комп’ютер (лише Glide)", screenshots) { on ->
        if (on && !ScreenshotSync.hasPermission(context)) {
            askPhotos.launch(ScreenshotSync.permission)
        } else {
            prefs.sendScreenshots = on
            screenshots = on
            ScreenshotSync.apply(context)
        }
    }
}

/** Glide-only: the computer may start calls (asks for the permission to call first). */
@Composable
private fun CallsFromComputerRow(connector: PairingConnector) {
    val context = LocalContext.current
    val prefs = remember { SetupPreferences(context) }
    var calls by remember { mutableStateOf(PhoneDialer.startsCalls(context)) }
    fun set(on: Boolean) {
        prefs.callsFromComputer = on
        calls = on
        connector.announceCallFeatures()
    }
    val askCalls = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { set(it) }
    SwitchRow("Дзвонити з комп’ютера", "Комп’ютер зможе починати дзвінок на цьому телефоні", calls) { on ->
        if (on && !PhoneDialer.hasPermission(context)) askCalls.launch(Manifest.permission.CALL_PHONE) else set(on)
    }
}

/** DigitizerPlugin settings: the finger "draw" button. */
@Composable
internal fun DigitizerSettings() {
    val context = LocalContext.current
    val prefs = remember { SetupPreferences(context) }
    var hidden by remember { mutableStateOf(prefs.digitizerHideDrawButton) }
    var side by remember { mutableStateOf(prefs.digitizerDrawButtonSide) }
    Group {
        SwitchRow("Сховати кнопку малювання", "Пальцем тоді лише рухається вказівник", hidden) {
            prefs.digitizerHideDrawButton = it; hidden = it
        }
        if (!hidden) {
            val sides = linkedMapOf("top_left" to "Вгорі ліворуч", "top_right" to "Вгорі праворуч",
                "bottom_left" to "Внизу ліворуч", "bottom_right" to "Внизу праворуч")
            ChoiceRow("Розташування кнопки", sides, side) { prefs.digitizerDrawButtonSide = it; side = it }
        }
    }
}


/** SftpSettingsFragment on Android 8-10: folders this computer may browse. */
@Composable
internal fun SftpFoldersSection(connector: PairingConnector?, deviceId: String?) {
    val context = LocalContext.current
    if (deviceId == null) {
        Caption("Підключіть комп’ютер, щоб вибрати папки для нього", Modifier.padding(horizontal = 4.dp))
        return
    }
    var folders by remember(deviceId) { mutableStateOf(SftpStorageList.get(context, deviceId)) }
    fun save(list: List<SftpStorage>) {
        SftpStorageList.set(context, deviceId, list)
        folders = list
        connector?.sftpStorageChanged(deviceId)
    }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null && folders.none { it.uri == uri }) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(uri,
                    android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION or android.content.Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
            }
            val name = runCatching {
                androidx.documentfile.provider.DocumentFile.fromTreeUri(context, uri)?.name
            }.getOrNull() ?: uri.lastPathSegment?.substringAfterLast(':')?.substringAfterLast('/') ?: "Папка"
            // Display names are the top-level directory names over SFTP: keep them unique.
            var unique = name
            var n = 2
            while (folders.any { it.displayName == unique }) unique = "$name ($n)".also { n++ }
            save(folders + SftpStorage(unique, uri))
        }
    }
    Group {
        ListRow(null, "Папки для комп’ютера (SFTP)", "На цій версії Android комп’ютер бачить лише вибрані папки") {
            SmallButton("Додати папку", tonal = true) { picker.launch(null) }
        }
        folders.forEach { folder ->
            ListRow(Icons.Outlined.Folder, folder.displayName, tone = Tone.NEUTRAL, singleLineTitle = true) {
                IconButton(onClick = {
                    runCatching {
                        context.contentResolver.releasePersistableUriPermission(folder.uri,
                            android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION or android.content.Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
                    }
                    save(folders - folder)
                }) { Icon(Icons.Outlined.Delete, "Прибрати ${folder.displayName}") }
            }
        }
    }
    Spacer(Modifier.height(8.dp))
}


/** The persistent notification (setting_persistent_notification). The theme lives on the Settings tab. */
@Composable
internal fun PersistentNotificationRow() {
    val context = LocalContext.current
    if (android.os.Build.VERSION.SDK_INT >= 26) {
        // setting_persistent_notification_oreo: Android controls it per channel.
        ListRow(null, "Постійне сповіщення", "Можна приховати в налаштуваннях каналу") {
            SmallButton("Відкрити") {
                context.startActivity(android.content.Intent(android.provider.Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS)
                    .putExtra(android.provider.Settings.EXTRA_APP_PACKAGE, context.packageName)
                    .putExtra(android.provider.Settings.EXTRA_CHANNEL_ID, GlideService.CHANNEL_ID)
                    .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK))
            }
        }
    } else {
        val prefs = remember { SetupPreferences(context) }
        var shown by remember { mutableStateOf(prefs.persistentNotification) }
        SwitchRow("Постійне сповіщення", "Показувати стан підключення в шторці", shown) {
            prefs.persistentNotification = it; shown = it
            GlideService.refresh(context)
        }
    }
}
