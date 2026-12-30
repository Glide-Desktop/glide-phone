package org.mindenit.glidephone

import android.Manifest
import android.content.BroadcastReceiver
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteDefaults
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteScaffold
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LifecycleStartEffect
import org.mindenit.glidephone.ui.theme.AppTheme
import org.mindenit.glidephone.ui.theme.ButtonShape
import org.mindenit.glidephone.ui.theme.GlidePhoneTheme
import org.mindenit.glidephone.ui.theme.LocalGlideColors
import org.mindenit.glidephone.ui.theme.MonoFamily

// ---------------------------------------------------------------------------
// Activity
// ---------------------------------------------------------------------------

class MainActivity : ComponentActivity() {
    companion object {
        /** Open a detail screen directly, e.g. "COMMANDS" from the persistent notification. */
        const val EXTRA_DETAIL = "detail"
        internal var pendingDetail by androidx.compose.runtime.mutableStateOf<String?>(null)
        /** Lets a screen take hardware keys (presenter volume keys). */
        internal var keyInterceptor: ((android.view.KeyEvent) -> Boolean)? = null
    }

    override fun onKeyDown(keyCode: Int, event: android.view.KeyEvent): Boolean =
        keyInterceptor?.invoke(event) == true || super.onKeyDown(keyCode, event)

    override fun onKeyUp(keyCode: Int, event: android.view.KeyEvent): Boolean =
        keyInterceptor?.invoke(event) == true || super.onKeyUp(keyCode, event)

    override fun onNewIntent(intent: android.content.Intent) {
        super.onNewIntent(intent)
        intent.getStringExtra(EXTRA_DETAIL)?.let { pendingDetail = it }
    }

    override fun onStart() {
        super.onStart()
        GlideHub.inForeground = true
    }

    /** Also after a permission dialog or the system settings. */
    override fun onResume() {
        super.onResume()
        GlideHub.connectorIfCreated()?.announceCallFeatures()
    }

    override fun onStop() {
        GlideHub.inForeground = false
        super.onStop()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.auto(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.auto(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT)
        )
        if (Build.VERSION.SDK_INT >= 29) window.isNavigationBarContrastEnforced = false
        intent?.getStringExtra(EXTRA_DETAIL)?.let { pendingDetail = it }
        setContent {
            GlidePhoneTheme {
                Surface(color = MaterialTheme.colorScheme.background) {
                    GlideApp()
                }
            }
        }
    }
}

// ---------------------------------------------------------------------------
// Domain
// ---------------------------------------------------------------------------

internal enum class Detail(val title: String, val icon: ImageVector) {
    FILES("Отримання файлів", Icons.Outlined.Folder),
    COMPUTER_FILES("Файли комп’ютера", Icons.Outlined.FolderOpen),
    NOTIFICATIONS("Сповіщення", Icons.Outlined.Notifications),
    PRESENTER("Презентація", Icons.Outlined.Slideshow),
    RING("Знайти телефон", Icons.Outlined.LocationOn),
    CLIPBOARD("Буфер обміну", Icons.Outlined.ContentPaste),
    BATTERY("Заряд батареї", Icons.Outlined.BatteryChargingFull),
    REMOTE("Тачпад і клавіатура", Icons.Outlined.Mouse),
    COMMANDS("Команди", Icons.Outlined.Terminal),
    MEDIA("Медіа й гучність", Icons.Outlined.PlayCircle),
    DIGITIZER("Графічний планшет", Icons.Outlined.Draw),
    DEVICES("Пристрої", Icons.Outlined.Devices),
    NETWORK("Мережа", Icons.Outlined.Lan),
    DEVICE_PLUGINS("Плагіни пристрою", Icons.Outlined.Extension),
    PHONE_CONTROL("Комп’ютер керує телефоном", Icons.Outlined.Mouse),
    SHARING("Що отримує комп’ютер", Icons.Outlined.Share),
    TV("Пульт для ТБ", Icons.Outlined.Tv),
    SETTINGS("Можливості", Icons.Outlined.Tune),
    PRIVACY("Приватність", Icons.Outlined.Shield),
    ABOUT("Про застосунок", Icons.Outlined.Info)
}

private data class Feature(
    val icon: ImageVector,
    val title: String,
    val description: String,
    val id: String,
    val detail: Detail
)

private val features = listOf(
    Feature(Icons.Outlined.Folder, "Файли", "Надсилайте посилання й нотатки на комп’ютер", FeatureId.FILES.key, Detail.FILES),
    Feature(Icons.Outlined.Notifications, "Сповіщення", "Показувати сповіщення телефону на комп’ютері", FeatureId.NOTIFICATIONS.key, Detail.NOTIFICATIONS),
    Feature(Icons.Outlined.Slideshow, "Віддалене керування", "Телефон як пульт і указка для презентацій", FeatureId.PRESENTER.key, Detail.PRESENTER),
    Feature(Icons.Outlined.LocationOn, "Знайти телефон", "Телефон задзвонить за командою з комп’ютера", FeatureId.RING.key, Detail.RING),
    Feature(Icons.Outlined.ContentPaste, "Буфер обміну", "Копіюйте на одному — вставляйте на іншому", FeatureId.CLIPBOARD.key, Detail.CLIPBOARD),
    Feature(Icons.Outlined.BatteryChargingFull, "Заряд батареї", "Стежте за зарядом телефону з комп’ютера", FeatureId.BATTERY.key, Detail.BATTERY)
)

internal data class RemoteDevice(val id: String, val name: String)

private fun toast(context: Context, text: String) =
    android.widget.Toast.makeText(context, text, android.widget.Toast.LENGTH_SHORT).show()

/** Wake-on-LAN off the main thread, reporting back with a toast. */
private fun wakeDevice(context: Context, connector: PairingConnector, id: String) {
    Thread {
        val ok = connector.wake(id)
        android.os.Handler(android.os.Looper.getMainLooper()).post {
            toast(context, if (ok) "Сигнал увімкнення надіслано" else "Не вдалося надіслати сигнал")
        }
    }.start()
}

// ---------------------------------------------------------------------------
// App root
// ---------------------------------------------------------------------------

@Composable
private fun GlideApp() {
    val context = LocalContext.current
    val preferences = remember { SetupPreferences(context) }
    var completed by remember { mutableStateOf(preferences.isSetupComplete) }
    var selectedFeatures by remember { mutableStateOf(preferences.selectedFeatures()) }
    var deviceName by remember { mutableStateOf(preferences.deviceName) }
    val setFeature: (String, Boolean) -> Unit = { id, selected ->
        selectedFeatures = preferences.setFeatureSelected(id, selected)
        if (id == FeatureId.NOTIFICATIONS.key && selected) NotificationBridge.refresh()
        if (id == FeatureId.BATTERY.key && selected) GlideHub.connectorIfCreated()?.broadcastBattery()
    }
    var step by rememberSaveable { mutableIntStateOf(0) }
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var detail by rememberSaveable { mutableStateOf<Detail?>(null) }
    // One level of history, so a detail opened from another detail returns to it.
    var previousDetail by rememberSaveable { mutableStateOf<Detail?>(null) }
    val openDetail: (Detail) -> Unit = { previousDetail = detail; detail = it }
    val closeDetail: () -> Unit = { detail = previousDetail; previousDetail = null }
    val connector = remember { GlideHub.connector(context) }
    val pairingEvent = GlideHub.pairingEvent
    val connectedDevices = GlideHub.connectedDevices
    val isRinging = GlideHub.isPhoneRinging || connector.isRinging
    val stopAlarm: () -> Unit = {
        connector.stopAlarm()
        GlideHub.isPhoneRinging = false
    }

    var selectedDeviceId by rememberSaveable { mutableStateOf<String?>(null) }
    val selectedDevice = connectedDevices.firstOrNull { it.id == selectedDeviceId }
        ?: connectedDevices.firstOrNull()
    LaunchedEffect(selectedDevice?.id) { connector.setTarget(selectedDevice?.id) }
    val peerBattery = selectedDevice?.let { GlideHub.peerBatteries[it.id] }
    val remoteCommands = selectedDevice?.let { GlideHub.remoteCommands[it.id] } ?: emptyList()

    // Go online (advertise + listen + background service) once setup is complete, asking
    // for the permissions that discovery and notifications depend on.
    val startPermissions = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
        if (result[Manifest.permission.ACCESS_LOCAL_NETWORK] == true) connector.restartServer()
    }
    LaunchedEffect(completed) {
        if (!completed) return@LaunchedEffect
        GlideHub.goOnline(context)
        val wanted = buildList {
            if (Build.VERSION.SDK_INT >= 37 && ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_LOCAL_NETWORK) != PackageManager.PERMISSION_GRANTED) {
                add(Manifest.permission.ACCESS_LOCAL_NETWORK)
            }
            if (Build.VERSION.SDK_INT >= 33 && !RemoteNotifications.hasPermission(context)) {
                add(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
        if (wanted.isNotEmpty()) startPermissions.launch(wanted.toTypedArray())
    }
    val advancedPermissions = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        connector.refreshTelephony()
    }
    val requestAdvanced: () -> Unit = {
        advancedPermissions.launch(arrayOf(
            Manifest.permission.READ_PHONE_STATE,
            Manifest.permission.READ_CALL_LOG,
            Manifest.permission.READ_CONTACTS,
            Manifest.permission.READ_SMS,
            Manifest.permission.SEND_SMS
        ))
    }

    val fileLauncher = rememberLauncherForActivityResult(ActivityResultContracts.GetMultipleContents()) { uris ->
        if (uris.isNotEmpty()) {
            val started = connector.sendFiles(uris)
            toast(context, if (started) "Надсилання файлу розпочато" else "Спочатку підключіть пристрій")
        }
    }
    val sendFile: () -> Unit = { fileLauncher.launch("*/*") }
    val ping: () -> Unit = {
        val sent = connector.sendPing()
        toast(context, if (sent) "Пінг надіслано" else "Пристрій не підтримує пінг")
    }
    val ring: () -> Unit = { connector.sendRing() }

    LaunchedEffect(MainActivity.pendingDetail, completed) {
        val requested = MainActivity.pendingDetail ?: return@LaunchedEffect
        if (completed) {
            runCatching { Detail.valueOf(requested) }.getOrNull()?.let { detail = it; previousDetail = null }
            MainActivity.pendingDetail = null
        }
    }

    BackHandler(enabled = detail != null || (!completed && step > 0) || (completed && tab != 0)) {
        when {
            detail != null -> closeDetail()
            !completed -> step--
            else -> tab = 0
        }
    }

    // Pairing prompts must be reachable from every screen; the setup's search step shows
    // the code inline instead, and setup announces the connection itself.
    PairingDialogs(
        connector, pairingEvent,
        showVerify = completed || step != 1,
        showConnected = completed
    ) { GlideHub.pairingEvent = it }

    if (!completed) {
        key(step) {
            Onboarding(
                step = step,
                deviceName = deviceName,
                connector = connector,
                pairingEvent = pairingEvent,
                onPairingEvent = { GlideHub.pairingEvent = it },
                selectedFeatures = selectedFeatures,
                onFeatureChange = setFeature,
                onBack = { step-- },
                onNext = {
                    if (step < 2) {
                        step++
                    } else {
                        preferences.completeSetup()
                        completed = true
                    }
                }
            )
        }
    } else if (isRinging) {
        RingingScreen(GlideHub.ringingFrom, stopAlarm)
    } else if (detail != null) {
        DetailScreen(
            detail = detail!!,
            connector = connector,
            isRinging = isRinging,
            onStopAlarm = stopAlarm,
            deviceId = selectedDevice?.id,
            lastClipboard = GlideHub.lastClipboard,
            peerBattery = peerBattery,
            remoteCommands = remoteCommands,
            deviceName = deviceName,
            pairingEvent = pairingEvent,
            onSelectDevice = { selectedDeviceId = it },
            onBack = closeDetail,
            onDetail = openDetail,
            selectedFeatures = selectedFeatures,
            onFeatureChange = setFeature,
            onAdvanced = requestAdvanced
        )
    } else {
        AppNavigation(tab, onTabChange = { tab = it }) {
            Box(Modifier.fillMaxSize().safeDrawingPadding(), contentAlignment = Alignment.TopCenter) {
                when (tab) {
                    0 -> HomeScreen(
                        devices = connectedDevices,
                        selectedDevice = selectedDevice,
                        onSelectDevice = { selectedDeviceId = it },
                        onDevices = { openDetail(Detail.DEVICES) },
                        onDetail = openDetail,
                        onSendFile = sendFile,
                        onPing = ping,
                        onRing = ring,
                        connector = connector
                    )
                    1 -> ControlScreen(selectedDevice, connector, remoteCommands, openDetail, onRing = ring, onPing = ping)
                    2 -> FilesScreen(selectedDevice, connector, selectedFeatures, openDetail, onSendFile = sendFile)
                    else -> SettingsScreen(
                        deviceName,
                        onRename = { name ->
                            preferences.setDeviceName(name)
                            deviceName = name
                            connector.setDeviceName(name)
                        },
                        connector = connector,
                        hasDevice = selectedDevice != null,
                        onDetail = openDetail
                    )
                }
            }
        }
    }
}

@Composable
private fun AppNavigation(tab: Int, onTabChange: (Int) -> Unit, content: @Composable () -> Unit) {
    val destinations = listOf(
        Icons.Outlined.Home to "Головна",
        Icons.Outlined.VideogameAsset to "Керування",
        Icons.Outlined.Folder to "Файли",
        Icons.Outlined.Tune to "Налаштування"
    )
    val navItemColors = NavigationSuiteDefaults.itemColors(
        navigationBarItemColors = NavigationBarItemDefaults.colors(
            selectedTextColor = MaterialTheme.colorScheme.onSurface,
            selectedIconColor = MaterialTheme.colorScheme.onPrimaryContainer,
            indicatorColor = MaterialTheme.colorScheme.primaryContainer
        ),
        navigationRailItemColors = NavigationRailItemDefaults.colors(
            selectedTextColor = MaterialTheme.colorScheme.onSurface,
            selectedIconColor = MaterialTheme.colorScheme.onPrimaryContainer,
            indicatorColor = MaterialTheme.colorScheme.primaryContainer
        )
    )
    NavigationSuiteScaffold(
        containerColor = MaterialTheme.colorScheme.background,
        navigationSuiteColors = NavigationSuiteDefaults.colors(
            navigationBarContainerColor = MaterialTheme.colorScheme.surfaceContainer,
            navigationRailContainerColor = MaterialTheme.colorScheme.surfaceContainer
        ),
        navigationSuiteItems = {
            destinations.forEachIndexed { index, (icon, label) ->
                item(
                    selected = tab == index,
                    onClick = { onTabChange(index) },
                    icon = { Icon(icon, contentDescription = null) },
                    label = { Text(label, style = MaterialTheme.typography.labelMedium) },
                    colors = navItemColors
                )
            }
        },
        content = content
    )
}

// ---------------------------------------------------------------------------
// Onboarding
// ---------------------------------------------------------------------------

@Composable
private fun Onboarding(
    step: Int,
    deviceName: String,
    connector: PairingConnector,
    pairingEvent: PairingConnector.Event?,
    onPairingEvent: (PairingConnector.Event?) -> Unit,
    selectedFeatures: Set<String>,
    onFeatureChange: (String, Boolean) -> Unit,
    onBack: () -> Unit,
    onNext: () -> Unit
) {
    val verification = (pairingEvent as? PairingConnector.Event.Verify)?.takeIf { step == 1 }
    Column(
        Modifier
            .fillMaxSize()
            .safeDrawingPadding()
            .widthIn(max = 560.dp)
    ) {
        if (step == 0) {
            Column(Modifier.weight(1f).padding(horizontal = 24.dp)) { WelcomeStep(onNext) }
        } else {
            StepHeader(current = if (step == 1) (if (verification != null) 3 else 2) else 4, total = 4, onBack = onBack)
            Column(Modifier.weight(1f).padding(horizontal = 24.dp)) {
                when {
                    verification != null -> CodeStep(verification, connector, onPairingEvent)
                    step == 1 -> FindComputerStep(deviceName, connector, pairingEvent, onPairingEvent, onNext)
                    else -> ChooseFeaturesStep(selectedFeatures, onFeatureChange, onNext)
                }
            }
        }
    }
}

@Composable
private fun ColumnScope.WelcomeStep(onNext: () -> Unit) {
    Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) { DeviceIllustration() }
    Text("З’єднайте телефон із Glide", style = MaterialTheme.typography.displaySmall, color = MaterialTheme.colorScheme.onBackground, modifier = Modifier.padding(horizontal = 4.dp))
    Spacer(Modifier.height(12.dp))
    Body("Файли, буфер обміну, сповіщення й медіа між телефоном і комп’ютером. Телефон стає тачпадом, пультом і клавіатурою.")
    Spacer(Modifier.height(24.dp))
    PrimaryButton("Почати", onNext, trailingIcon = Icons.AutoMirrored.Outlined.ArrowForward)
    Spacer(Modifier.height(16.dp))
    StepBars(current = 1, total = 4, Modifier.fillMaxWidth())
    Spacer(Modifier.height(24.dp))
}

@Composable
private fun ColumnScope.FindComputerStep(
    deviceName: String,
    connector: PairingConnector,
    pairingEvent: PairingConnector.Event?,
    onPairingEvent: (PairingConnector.Event?) -> Unit,
    onNext: () -> Unit
) {
    // Move on once the computer confirms; ignore a connection that was already shown.
    val initialEvent = remember { pairingEvent }
    LaunchedEffect(pairingEvent) {
        if (pairingEvent is PairingConnector.Event.Connected && pairingEvent != initialEvent) onNext()
    }
    Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
        Spacer(Modifier.height(8.dp))
        Text("Знайдіть свій комп’ютер", style = MaterialTheme.typography.headlineMedium, color = MaterialTheme.colorScheme.onBackground, modifier = Modifier.padding(horizontal = 4.dp))
        Spacer(Modifier.height(8.dp))
        Body("Шукаємо комп’ютери з Glide Phone у вашій мережі Wi-Fi.")
        Spacer(Modifier.height(20.dp))
        Radar(Modifier.fillMaxWidth().height(168.dp))
        Spacer(Modifier.height(20.dp))
        DeviceDiscoverySection(
            deviceName = deviceName,
            connector = connector,
            pairingEvent = pairingEvent,
            onPairingEvent = onPairingEvent,
            autoStart = true
        )
        Spacer(Modifier.height(16.dp))
        TipCard(
            "Не бачите комп’ютер?",
            "Відкрийте на ньому Glide Phone і під’єднайте обидва пристрої до однієї мережі Wi-Fi."
        )
        Spacer(Modifier.height(16.dp))
    }
    if (connector.online) PrimaryButton("Далі", onNext, trailingIcon = Icons.AutoMirrored.Outlined.ArrowForward)
    else GhostButton("Пропустити", onNext, Modifier.fillMaxWidth())
    Spacer(Modifier.height(24.dp))
}

/** Setup step 3: the pairing code, inline instead of a dialog. */
@Composable
private fun ColumnScope.CodeStep(
    verification: PairingConnector.Event.Verify,
    connector: PairingConnector,
    onPairingEvent: (PairingConnector.Event?) -> Unit
) {
    Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
        Spacer(Modifier.height(8.dp))
        Text("Підтвердьте підключення", style = MaterialTheme.typography.headlineMedium, color = MaterialTheme.colorScheme.onBackground, modifier = Modifier.padding(horizontal = 4.dp))
        Spacer(Modifier.height(8.dp))
        Body("Порівняйте код із пристроєм «${verification.name}» і підтвердьте сполучення на обох пристроях.")
        Spacer(Modifier.height(20.dp))
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.fillMaxWidth().padding(vertical = 24.dp, horizontal = 16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                MicroLabel("Код сполучення")
                Spacer(Modifier.height(14.dp))
                Text(verification.code, fontFamily = MonoFamily, fontSize = 40.sp, lineHeight = 48.sp,
                    fontWeight = FontWeight.Medium, letterSpacing = 2.sp, color = MaterialTheme.colorScheme.onSurface)
                Spacer(Modifier.height(14.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Outlined.Smartphone, null, Modifier.size(16.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.width(6.dp))
                    Caption("Цей телефон")
                    Icon(Icons.Outlined.SyncAlt, null, Modifier.padding(horizontal = 10.dp).size(16.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    Icon(Icons.Outlined.Laptop, null, Modifier.size(16.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.width(6.dp))
                    Caption(verification.name)
                }
            }
        }
        Spacer(Modifier.height(20.dp))
        Group {
            ListRow(Icons.Outlined.Lock, "Шифроване з’єднання", "TLS із сертифікатами обох пристроїв. Дані не йдуть на сторонні сервери.", tone = Tone.OK)
            ListRow(Icons.Outlined.HourglassEmpty, "Очікуємо на відповідь комп’ютера", "Підтвердіть і там, у вікні Glide Phone", tone = Tone.NEUTRAL)
        }
        Spacer(Modifier.height(16.dp))
    }
    PrimaryButton("Код збігається", {
        connector.decide(verification.id, true)
        onPairingEvent(PairingConnector.Event.Connecting)
    }, leadingIcon = Icons.Outlined.Check)
    Spacer(Modifier.height(8.dp))
    GhostButton("Скасувати", {
        connector.decide(verification.id, false); connector.cancel(); onPairingEvent(null)
    }, Modifier.fillMaxWidth())
    Spacer(Modifier.height(24.dp))
}

@Composable
private fun ColumnScope.ChooseFeaturesStep(
    selectedFeatures: Set<String>,
    onFeatureChange: (String, Boolean) -> Unit,
    onNext: () -> Unit
) {
    Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
        Spacer(Modifier.height(8.dp))
        GlideHub.connectedDevices.firstOrNull()?.let {
            Badge("${it.name} підключено")
            Spacer(Modifier.height(8.dp))
        }
        Text("Що синхронізувати", style = MaterialTheme.typography.headlineMedium, color = MaterialTheme.colorScheme.onBackground, modifier = Modifier.padding(horizontal = 4.dp))
        Spacer(Modifier.height(8.dp))
        Body("Усе можна змінити пізніше в налаштуваннях.")
        Spacer(Modifier.height(20.dp))
        FeatureToggleList(selectedFeatures, onFeatureChange)
        Spacer(Modifier.height(16.dp))
    }
    PrimaryButton("Завершити", onNext)
    Spacer(Modifier.height(24.dp))
}

// ---------------------------------------------------------------------------
// Home
// ---------------------------------------------------------------------------

@Composable
internal fun HomeScreen(
    devices: List<RemoteDevice>,
    selectedDevice: RemoteDevice?,
    onSelectDevice: (String) -> Unit,
    onDevices: () -> Unit,
    onDetail: (Detail) -> Unit,
    onSendFile: () -> Unit = {},
    onPing: () -> Unit = {},
    onRing: () -> Unit = {},
    connector: PairingConnector? = null
) {
    val context = LocalContext.current
    ScreenColumn {
        Spacer(Modifier.height(8.dp))
        if (selectedDevice == null) {
            val paired = remember(devices) { connector?.pairedDevices().orEmpty() }
            val sleeping = paired.firstOrNull()
            if (sleeping == null) {
                Text("Підключіть пристрій", style = MaterialTheme.typography.headlineMedium, color = MaterialTheme.colorScheme.onBackground, modifier = Modifier.padding(horizontal = 4.dp))
                Spacer(Modifier.height(8.dp))
                Body("Підключіть комп’ютер, щоб ділитися файлами, отримувати сповіщення та керувати ним із телефону.")
                Spacer(Modifier.height(20.dp))
                InfoCard(Icons.Outlined.Devices, "Немає підключених пристроїв", "Відкрийте «Пристрої», щоб знайти комп’ютер у спільній мережі Wi-Fi.")
                Spacer(Modifier.height(20.dp))
                PrimaryButton("Мої пристрої", onDevices, trailingIcon = Icons.AutoMirrored.Outlined.ArrowForward)
            } else {
                DeviceSwitcher(sleeping.name, "Сполучено, не в мережі", online = false, onClick = onDevices)
                Spacer(Modifier.height(16.dp))
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Box(Modifier.size(72.dp).background(LocalGlideColors.current.fill, CircleShape), contentAlignment = Alignment.Center) {
                            Icon(Icons.Outlined.PowerSettingsNew, null, Modifier.size(32.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Spacer(Modifier.height(12.dp))
                        Text("«${sleeping.name}» спить або вимкнений", style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onSurface, textAlign = TextAlign.Center)
                        Spacer(Modifier.height(12.dp))
                        Text(
                            if (sleeping.macs.isNotEmpty()) "Пристрій підключиться знову, щойно з’явиться в мережі. Можна розбудити його звідси."
                            else "Пристрій підключиться знову, щойно з’явиться в мережі.",
                            style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center
                        )
                        if (sleeping.macs.isNotEmpty() && connector != null) {
                            Spacer(Modifier.height(16.dp))
                            PrimaryButton("Увімкнути", { wakeDevice(context, connector, sleeping.id) }, leadingIcon = Icons.Outlined.PowerSettingsNew)
                            Spacer(Modifier.height(12.dp))
                            Caption("Wake-on-LAN · працює, коли комп’ютер у тій самій мережі й живлення підключене", textAlign = TextAlign.Center)
                        }
                    }
                }
                if (connector != null) QueuedLinks(connector, sleeping.id)
                Spacer(Modifier.height(16.dp))
                // What needs the computer stays visible but dimmed until it is back.
                TileGrid(3, listOf(
                    Triple(Icons.AutoMirrored.Outlined.Send, "Надіслати файл") {},
                    Triple(Icons.Outlined.Mouse, "Тачпад") {},
                    Triple(Icons.Outlined.NotificationsActive, "Знайти «${sleeping.name}»") {}
                ), enabled = false)
                Spacer(Modifier.height(16.dp))
                OutlineButton("Мої пристрої", onDevices, Modifier.fillMaxWidth())
            }
            return@ScreenColumn
        }

        var showDevices by rememberSaveable { mutableStateOf(false) }
        Box {
            val network = remember(selectedDevice.id) { connector?.peerAddress(selectedDevice.id)?.let(PeerNetwork::describe) }
            DeviceSwitcher(selectedDevice.name, listOfNotNull("Підключено", network).joinToString(" · "), online = true) {
                if (devices.size > 1) showDevices = true else onDevices()
            }
            DropdownMenu(expanded = showDevices, onDismissRequest = { showDevices = false }) {
                devices.forEach { device ->
                    DropdownMenuItem(
                        text = { Text(device.name) },
                        onClick = {
                            onSelectDevice(device.id)
                            showDevices = false
                        },
                        trailingIcon = if (device.id == selectedDevice.id) {
                            { Icon(Icons.Outlined.Check, null, tint = MaterialTheme.colorScheme.primary) }
                        } else null
                    )
                }
                HorizontalDivider()
                DropdownMenuItem(text = { Text("Усі пристрої") }, onClick = { showDevices = false; onDevices() })
            }
        }
        Spacer(Modifier.height(16.dp))

        val phone = phoneBattery()
        val peer = GlideHub.peerBatteries[selectedDevice.id]
        if (phone != null || peer != null) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                peer?.let { BatteryStat(selectedDevice.name, it.first, it.second, Modifier.weight(1f)) }
                phone?.let { BatteryStat("Цей телефон", it.charge, it.charging, Modifier.weight(1f)) }
            }
            Spacer(Modifier.height(16.dp))
        }

        TileGrid(3, listOf(
            Triple(Icons.AutoMirrored.Outlined.Send, "Надіслати файл", onSendFile),
            Triple(Icons.Outlined.ContentPaste, "Буфер обміну") { onDetail(Detail.CLIPBOARD) },
            Triple(Icons.Outlined.Mouse, "Тачпад") { onDetail(Detail.REMOTE) },
            Triple(Icons.Outlined.Slideshow, "Презентація") { onDetail(Detail.PRESENTER) },
            Triple(Icons.Outlined.NotificationsActive, "Знайти «${selectedDevice.name}»", onRing),
            Triple(Icons.Outlined.WifiTethering, "Пінг", onPing)
        ))

        if (connector != null) NowPlayingCard(connector, selectedDevice.id) { onDetail(Detail.MEDIA) }

        val commands = GlideHub.remoteCommands[selectedDevice.id].orEmpty()
        if (commands.isNotEmpty()) {
            Spacer(Modifier.height(16.dp))
            SectionHeader("Команди", "Усі") { onDetail(Detail.COMMANDS) }
            Spacer(Modifier.height(8.dp))
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                commands.forEach { cmd ->
                    OutlinedButton(
                        onClick = { connector?.sendRunCommandRequest(cmd.key) },
                        shape = ButtonShape,
                        contentPadding = PaddingValues(horizontal = 12.dp),
                        modifier = Modifier.heightIn(min = 40.dp)
                    ) { Text(cmd.name.ifBlank { "Команда" }, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface) }
                }
            }
        }

        ReceivedSection("Отримано з «${selectedDevice.name}»", actionLabel = "Файли") { onDetail(Detail.FILES) }
    }
}

/** This phone's battery, followed while the app is on screen. */
@Composable
private fun phoneBattery(): BatterySnapshot? {
    val context = LocalContext.current
    val filter = IntentFilter(Intent.ACTION_BATTERY_CHANGED)
    var battery by remember { mutableStateOf(context.registerReceiver(null, filter)?.let(BatterySnapshot::fromIntent)) }
    LifecycleStartEffect(context) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) { battery = BatterySnapshot.fromIntent(intent) }
        }
        context.registerReceiver(receiver, filter)
        onStopOrDispose { context.unregisterReceiver(receiver) }
    }
    return battery
}

@Composable
private fun DeviceSwitcher(name: String, status: String, online: Boolean, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.medium)
            .clickable(onClick = onClick)
            .semantics { contentDescription = "Змінити пристрій" }
            .padding(start = 4.dp, end = 8.dp, top = 4.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            Modifier.size(48.dp)
                .background(LocalGlideColors.current.card, MaterialTheme.shapes.medium)
                .border(1.dp, LocalGlideColors.current.cardBorder, MaterialTheme.shapes.medium),
            contentAlignment = Alignment.Center
        ) {
            Icon(Icons.Outlined.Laptop, null, tint = if (online) MaterialTheme.colorScheme.onSurface else LocalGlideColors.current.fgMuted)
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(name, style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onBackground, maxLines = 1, overflow = TextOverflow.Ellipsis)
            StatusLine(status, if (online) LocalGlideColors.current.connectedDot else LocalGlideColors.current.fgMuted)
        }
        Icon(Icons.Outlined.KeyboardArrowDown, null, tint = LocalGlideColors.current.fgMuted)
    }
}

@Composable
private fun BatteryStat(label: String, charge: Int, charging: Boolean, modifier: Modifier = Modifier) {
    Column(
        modifier
            .background(LocalGlideColors.current.card, MaterialTheme.shapes.medium)
            .border(1.dp, LocalGlideColors.current.cardBorder, MaterialTheme.shapes.medium)
            .padding(horizontal = 14.dp, vertical = 12.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
            if (charging) {
                Spacer(Modifier.width(6.dp))
                Icon(Icons.Outlined.Bolt, "Заряджається", Modifier.size(16.dp), tint = LocalGlideColors.current.connectedDot)
            }
        }
        Text("$charge %", fontSize = 22.sp, lineHeight = 28.sp, fontWeight = FontWeight(650), color = MaterialTheme.colorScheme.onSurface)
        Spacer(Modifier.height(4.dp))
        Meter(charge / 100f, if (charging) LocalGlideColors.current.connectedDot else MaterialTheme.colorScheme.primary)
    }
}

/** The computer's first player, with the basic transport controls (MPRIS). */
@Composable
private fun NowPlayingCard(connector: PairingConnector, deviceId: String, onOpen: () -> Unit) {
    val player = GlideHub.mediaPlayers[deviceId]?.firstOrNull()
    LaunchedEffect(deviceId) { connector.requestMediaPlayers() }
    LaunchedEffect(player) { if (player != null) connector.requestMediaState(player) }
    val state = player?.let { GlideHub.mediaStates[GlideHub.mediaKey(deviceId, it)] } ?: return
    val now = tickingNow(state.isPlaying)
    Spacer(Modifier.height(16.dp))
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                AlbumArt(state, 56.dp)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(state.title.ifBlank { player }, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    val position = if (state.length > 0) " · ${formatMediaTime(state.currentPosition(now))} / ${formatMediaTime(state.length)}" else ""
                    Caption(player + position)
                }
                IconButton(onClick = onOpen) { Icon(Icons.AutoMirrored.Outlined.VolumeUp, "Гучність і плеєри") }
            }
            if (state.length > 0) {
                Spacer(Modifier.height(10.dp))
                Meter(state.currentPosition(now).toFloat() / state.length)
            }
            Spacer(Modifier.height(10.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(20.dp, Alignment.CenterHorizontally)) {
                IconButton(onClick = { connector.sendMediaAction(player, "Previous") }, enabled = state.canGoPrevious) {
                    Icon(Icons.Outlined.SkipPrevious, "Попередній трек")
                }
                FilledIconButton(onClick = { connector.sendMediaAction(player, "PlayPause") }) {
                    if (state.isPlaying) Icon(Icons.Outlined.Pause, "Пауза") else Icon(Icons.Outlined.PlayArrow, "Відтворити")
                }
                IconButton(onClick = { connector.sendMediaAction(player, "Next") }, enabled = state.canGoNext) {
                    Icon(Icons.Outlined.SkipNext, "Наступний трек")
                }
            }
        }
    }
}

@Composable
internal fun AlbumArt(state: PairingConnector.MediaState?, size: Dp) {
    val artBytes = state?.albumArtUrl?.takeIf { it.isNotEmpty() }?.let { GlideHub.mediaArt[it] }
    val px = with(LocalDensity.current) { size.roundToPx() }
    val art = remember(artBytes, px) { artBytes?.let { decodeCover(it, px)?.asImageBitmap() } }
    val shape = if (size > 64.dp) MaterialTheme.shapes.medium else MaterialTheme.shapes.small
    if (art != null) {
        androidx.compose.foundation.Image(
            art, contentDescription = "Обкладинка",
            modifier = Modifier.size(size).clip(shape),
            contentScale = androidx.compose.ui.layout.ContentScale.Crop
        )
    } else {
        Box(Modifier.size(size).background(LocalGlideColors.current.tonal, shape), contentAlignment = Alignment.Center) {
            Icon(Icons.Outlined.MusicNote, null, Modifier.size(size * 0.4f), tint = LocalGlideColors.current.fgMuted)
        }
    }
}

/** The last link, text or file the computer sent, if any. */
/** Links shared while the computer was away (ShareActivity queues them); each can be cancelled. */
@Composable
private fun QueuedLinks(connector: PairingConnector, deviceId: String) {
    var queued by remember(deviceId) { mutableStateOf(connector.queuedUrls(deviceId)) }
    if (queued.isEmpty()) return
    Spacer(Modifier.height(16.dp))
    MicroLabel("Чекає на підключення", Modifier.padding(horizontal = 4.dp))
    Spacer(Modifier.height(8.dp))
    Group {
        queued.forEach { url ->
            ListRow(Icons.Outlined.Link, url.substringAfter("://").removeSuffix("/"), "Посилання відкриється, коли пристрій підключиться",
                tone = Tone.NEUTRAL, singleLineTitle = true) {
                IconButton(onClick = { connector.unqueueUrl(deviceId, url); queued = connector.queuedUrls(deviceId) }, Modifier.size(40.dp)) {
                    Icon(Icons.Outlined.Close, "Скасувати «$url»", Modifier.size(20.dp))
                }
            }
        }
    }
}

/** Running and recent file transfers with progress, cancel and open. */
@Composable
private fun TransfersSection() {
    val context = LocalContext.current
    val transfers = TransferNotifications.transfers
    if (transfers.isEmpty()) return
    Spacer(Modifier.height(16.dp))
    SectionHeader("Передачі", if (transfers.any { it.finished }) "Очистити" else null) { TransferNotifications.clearFinished() }
    Spacer(Modifier.height(8.dp))
    Group {
        transfers.forEach { t ->
            val name = when {
                t.fileName.isEmpty() -> if (t.fileCount == 1) "1 файл" else "Файлів: ${t.fileCount}"
                t.fileCount > 1 -> "${t.fileName} (${t.fileIndex} з ${t.fileCount})"
                else -> t.fileName
            }
            val direction = if (t.outgoing) "На «${t.device}»" else "З «${t.device}»"
            val state = when {
                !t.finished -> if (t.totalBytes > 0 && t.bytes >= 0) UiFormat.progress(t.bytes, t.totalBytes)
                    else if (t.percent >= 0) "${t.percent} %" else "Передається…"
                t.cancelled -> "скасовано"
                t.failed > 0 -> "не вдалося: ${t.failed} з ${t.fileCount}"
                t.outgoing -> "надіслано"
                else -> "отримано"
            }
            Column(Modifier.fillMaxWidth().rowSurface()) {
                ListRow(
                    if (t.outgoing) Icons.Outlined.Upload else Icons.Outlined.Download, name, "$direction · $state",
                    tone = when { t.failed > 0 -> Tone.DANGER; t.finished -> Tone.OK; else -> Tone.ACCENT },
                    singleLineTitle = true
                ) {
                    if (!t.finished) {
                        IconButton(onClick = { TransferNotifications.cancel(t.id) }, Modifier.size(40.dp)) {
                            Icon(Icons.Outlined.Close, "Скасувати передавання «$name»", Modifier.size(20.dp))
                        }
                    } else if (t.open != null) {
                        SmallButton("Відкрити") {
                            runCatching {
                                context.startActivity(Intent(Intent.ACTION_VIEW).setDataAndType(t.open, context.contentResolver.getType(t.open))
                                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION))
                            }
                        }
                    }
                }
                if (!t.finished && t.percent >= 0) {
                    Box(Modifier.padding(start = 64.dp, end = 16.dp, bottom = 12.dp)) { Meter(t.percent / 100f) }
                }
            }
        }
    }
}

@Composable
private fun ReceivedSection(title: String, actionLabel: String? = null, onAction: () -> Unit = {}) {
    val context = LocalContext.current
    val share = GlideHub.lastShare
    val file = GlideHub.lastFile
    val shared = share?.url ?: share?.text
    if ((share == null || shared.isNullOrBlank()) && file == null) return
    Spacer(Modifier.height(16.dp))
    SectionHeader(title, actionLabel, onAction)
    Spacer(Modifier.height(8.dp))
    Group {
        if (share != null && !shared.isNullOrBlank()) {
            // Only web links open from here (no intent:, file:, content: from the computer).
            val scheme = share.url?.let { runCatching { android.net.Uri.parse(it).scheme?.lowercase() }.getOrNull() }
            val openable = share.url != null && (scheme == "http" || scheme == "https")
            ListRow(
                if (share.url != null) Icons.Outlined.Link else Icons.AutoMirrored.Outlined.Notes,
                shared, if (share.url != null) "Посилання" else "Текст", tone = Tone.NEUTRAL, singleLineTitle = true
            ) {
                if (openable) {
                    SmallButton("Відкрити") { runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, android.net.Uri.parse(share.url))) } }
                }
                SmallButton("Копіювати") {
                    (context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager)
                        ?.setPrimaryClip(ClipData.newPlainText("Glide Phone", shared))
                }
            }
        }
        if (file != null) {
            ListRow(
                Icons.Outlined.Description, file.fileName,
                if (file.success) "Файл отримано" else "Не вдалося отримати файл",
                tone = if (file.success) Tone.NEUTRAL else Tone.DANGER, singleLineTitle = true
            )
        }
    }
}

// ---------------------------------------------------------------------------
// Control tab
// ---------------------------------------------------------------------------

@Composable
private fun ControlScreen(
    selectedDevice: RemoteDevice?,
    connector: PairingConnector,
    commands: List<PairingConnector.RemoteCommand>,
    onDetail: (Detail) -> Unit,
    onRing: () -> Unit,
    onPing: () -> Unit
) {
    ScreenColumn {
        TabHeader("Керування", selectedDevice)
        val tiles = buildList {
            add(TileSpec(Icons.Outlined.Mouse, "Тачпад і клавіатура", "Вказівник, кліки, текст", Detail.REMOTE))
            add(TileSpec(Icons.Outlined.PlayCircle, "Медіа й гучність", "Плеєри та аудіовиходи", Detail.MEDIA))
            add(TileSpec(Icons.Outlined.Slideshow, "Презентація", "Слайди та указка", Detail.PRESENTER))
            add(TileSpec(Icons.Outlined.Tv, "Пульт для ТБ", "Стрілки, «Назад», голос", Detail.TV))
            add(TileSpec(Icons.Outlined.Draw, "Графічний планшет", "Малювання пальцем чи стилусом", Detail.DIGITIZER))
            add(TileSpec(Icons.Outlined.Terminal, "Команди",
                if (commands.isEmpty()) "Команди з комп’ютера" else "Команд: ${commands.size}", Detail.COMMANDS))
        }
        tiles.chunked(2).forEach { row ->
            Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { tile ->
                    QuickTile(tile.icon, tile.title, Modifier.weight(1f).fillMaxHeight(), sub = tile.sub, big = true) { onDetail(tile.detail) }
                }
                if (row.size == 1) Spacer(Modifier.weight(1f))
            }
            Spacer(Modifier.height(8.dp))
        }
        Spacer(Modifier.height(10.dp))
        MicroLabel("Швидкі дії")
        Spacer(Modifier.height(8.dp))
        Group {
            ListRow(Icons.Outlined.NotificationsActive, selectedDevice?.let { "Знайти «${it.name}»" } ?: "Знайти комп’ютер", "Гучний сигнал на комп’ютері", tone = Tone.NEUTRAL) {
                SmallButton("Подзвонити", tonal = true, enabled = selectedDevice != null, onClick = onRing)
            }
            ListRow(Icons.Outlined.WifiTethering, "Пінг", "Перевірити зв’язок", tone = Tone.NEUTRAL) {
                SmallButton("Надіслати", tonal = true, enabled = selectedDevice != null, onClick = onPing)
            }
        }
    }
}

private data class TileSpec(val icon: ImageVector, val title: String, val sub: String, val detail: Detail)

// ---------------------------------------------------------------------------
// Files tab
// ---------------------------------------------------------------------------

@Composable
private fun FilesScreen(
    selectedDevice: RemoteDevice?,
    connector: PairingConnector,
    selectedFeatures: Set<String>,
    onDetail: (Detail) -> Unit,
    onSendFile: () -> Unit
) {
    val context = LocalContext.current
    var shareContent by rememberSaveable { mutableStateOf("") }
    val canShare = shareContent.isNotBlank() && connector.online && FeatureId.FILES.key in selectedFeatures
    ScreenColumn {
        TabHeader("Файли", selectedDevice)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = onSendFile, Modifier.weight(1f).heightIn(min = 56.dp), shape = ButtonShape) {
                Icon(Icons.AutoMirrored.Outlined.Send, null, Modifier.size(20.dp))
                Spacer(Modifier.width(8.dp))
                Text("Надіслати файли")
            }
            if (connector.supportsComputerFiles) {
                FilledTonalButton(onClick = { onDetail(Detail.COMPUTER_FILES) }, Modifier.weight(1f).heightIn(min = 56.dp), shape = ButtonShape) {
                    Icon(Icons.Outlined.FolderOpen, null, Modifier.size(20.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Файли комп’ютера", maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
        Spacer(Modifier.height(12.dp))
        OutlinedTextField(
            value = shareContent,
            onValueChange = { shareContent = it },
            modifier = Modifier.fillMaxWidth(),
            placeholder = { Text("URL або нотатка") },
            leadingIcon = { Icon(Icons.Outlined.Link, null) },
            label = { Text("URL або текст") },
            singleLine = true
        )
        Spacer(Modifier.height(8.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlineButton("Відкрити URL", { if (connector.sendShareUrl(shareContent)) shareContent = "" }, Modifier.weight(1f), enabled = canShare)
            OutlineButton("Як текст", { if (connector.sendShareText(shareContent)) shareContent = "" }, Modifier.weight(1f), enabled = canShare)
        }

        Spacer(Modifier.height(16.dp))
        MicroLabel("Буфер обміну")
        Spacer(Modifier.height(8.dp))
        val lastClipboard = GlideHub.lastClipboard
        Group {
            ListRow(Icons.Outlined.ContentPaste, "Буфер телефону", "Скопійоване зараз", tone = Tone.NEUTRAL) {
                SmallButton("На комп’ютер", tonal = true, enabled = connector.online) {
                    val clip = (context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager)
                        ?.primaryClip?.getItemAt(0)?.text?.toString()
                    if (!clip.isNullOrEmpty()) connector.sendClipboard(clip)
                }
            }
            ListRow(Icons.Outlined.Laptop, lastClipboard?.ifBlank { null } ?: "Поки нічого", "Останнє з комп’ютера",
                tone = Tone.NEUTRAL, singleLineTitle = true) {
                if (!lastClipboard.isNullOrBlank()) SmallButton("Копіювати") {
                    (context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager)
                        ?.setPrimaryClip(ClipData.newPlainText("Glide Phone", lastClipboard))
                }
            }
            FeatureNavRow(Icons.Outlined.EditNote, "Надіслати текст у буфер", "Набрати й надіслати на комп’ютер") { onDetail(Detail.CLIPBOARD) }
        }

        TransfersSection()

        ReceivedSection("Отримано")

        Spacer(Modifier.height(16.dp))
        Group {
            FeatureNavRow(Icons.Outlined.Download, "Отримання файлів", "Папка, звук після передавання, знімки екрана") { onDetail(Detail.FILES) }
        }
    }
}

// ---------------------------------------------------------------------------
// Devices
// ---------------------------------------------------------------------------

@Composable
private fun DevicesScreen(
    deviceName: String,
    connector: PairingConnector,
    pairingEvent: PairingConnector.Event?,
    selectedId: String?,
    onSelect: (String) -> Unit,
    onAddByAddress: () -> Unit,
    onPairingEvent: (PairingConnector.Event?) -> Unit
) {
    DeviceDiscoverySection(
        deviceName = deviceName,
        connector = connector,
        pairingEvent = pairingEvent,
        onPairingEvent = onPairingEvent,
        autoStart = false,
        selectedId = selectedId,
        onSelect = onSelect
    )
    Spacer(Modifier.height(20.dp))
    OutlinedButton(onClick = onAddByAddress, Modifier.fillMaxWidth().heightIn(min = 48.dp), shape = ButtonShape) {
        Icon(Icons.Outlined.Add, null, Modifier.size(20.dp))
        Spacer(Modifier.width(8.dp))
        Text("Додати за IP-адресою", color = MaterialTheme.colorScheme.onSurface)
    }
    Spacer(Modifier.height(8.dp))
    Caption("Не бачите комп’ютер? Відкрийте Glide Phone на ньому й під’єднайте обидва пристрої до однієї мережі Wi-Fi.",
        Modifier.fillMaxWidth(), textAlign = TextAlign.Center)
}

// ---------------------------------------------------------------------------
// Shared discovery + pairing
// ---------------------------------------------------------------------------

@Composable
private fun DeviceDiscoverySection(
    deviceName: String,
    connector: PairingConnector,
    pairingEvent: PairingConnector.Event?,
    onPairingEvent: (PairingConnector.Event?) -> Unit,
    autoStart: Boolean,
    selectedId: String? = null,
    onSelect: ((String) -> Unit)? = null
) {
    val context = LocalContext.current
    var services by remember { mutableStateOf(emptySet<String>()) }
    var searching by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    var permissionDenied by remember { mutableStateOf(false) }
    var resolving by remember { mutableStateOf(false) }
    var resolveFailed by remember { mutableStateOf(false) }
    var namesVersion by remember { mutableIntStateOf(0) }

    val discovery = remember {
        NearbyDiscovery(context) { found, active, error ->
            services = found
            searching = active
            failed = error
            namesVersion++
        }
    }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        permissionDenied = !granted
        if (granted) {
            connector.restartServer()
            discovery.start()
        }
    }
    // A search holds the multicast lock: pause it while the app is off screen.
    var paused by remember { mutableStateOf(false) }
    LifecycleStartEffect(discovery) {
        if (paused) { paused = false; discovery.start() }
        onStopOrDispose { paused = searching; discovery.stop() }
    }

    fun needsPermission() = Build.VERSION.SDK_INT >= 37 &&
        ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_LOCAL_NETWORK) != PackageManager.PERMISSION_GRANTED

    fun startSearch() {
        if (needsPermission()) permission.launch(Manifest.permission.ACCESS_LOCAL_NETWORK)
        else {
            permissionDenied = false
            connector.refreshAdvertise()
            discovery.start()
        }
    }

    fun stopSearch() {
        discovery.stop()
        searching = false
        services = emptySet()
        resolving = false
        resolveFailed = false
    }

    fun connectTo(id: String) {
        // A device whose link is already open can be asked to pair right away.
        if (connector.requestPairing(id)) return
        if (resolving) return
        resolving = true
        resolveFailed = false
        discovery.resolve(id) { candidate ->
            resolving = false
            if (candidate != null) connector.start(candidate, deviceName) else resolveFailed = true
        }
    }

    LaunchedEffect(autoStart) {
        connector.startServer()
        connector.refreshAdvertise()
        if (autoStart && !needsPermission()) discovery.start()
    }

    // Search control
    if (!autoStart) {
        if (searching) OutlineButton("Зупинити пошук", { stopSearch() }, Modifier.fillMaxWidth())
        else PrimaryButton("Шукати пристрої", { startSearch() }, leadingIcon = Icons.Outlined.Search)
        Spacer(Modifier.height(16.dp))
    }

    // Pairing status
    when (pairingEvent) {
        PairingConnector.Event.Connecting -> {
            InfoCard(Icons.Outlined.Search, "Підключення", "Очікуємо на відповідь комп’ютера.")
            GhostButton("Скасувати", { connector.cancel(); onPairingEvent(null) })
            Spacer(Modifier.height(8.dp))
        }
        is PairingConnector.Event.Disconnected -> {
            InfoCard(Icons.Outlined.Info, "Зв’язок втрачено", "Пристрій підключиться знову, щойно з’явиться в мережі.")
            Spacer(Modifier.height(12.dp))
        }
        PairingConnector.Event.Failed -> {
            InfoCard(Icons.Outlined.Info, "Не вдалося сполучити", "Запит відхилено або минув час очікування.", warn = true)
            Spacer(Modifier.height(12.dp))
        }
        PairingConnector.Event.UpdateRequired -> {
            InfoCard(Icons.Outlined.Info, "Потрібне оновлення", "Оновіть Glide Phone на комп’ютері, щоб безпечно сполучити пристрої.", warn = true)
            Spacer(Modifier.height(12.dp))
        }
        else -> Unit
    }

    // Paired and connected devices
    val connected = GlideHub.connectedDevices
    if (connected.isNotEmpty()) {
        MicroLabel("Підключені")
        Spacer(Modifier.height(8.dp))
        Group {
            connected.forEach { device ->
                val chosen = onSelect != null && device.id == (selectedId ?: connected.first().id)
                val battery = GlideHub.peerBatteries[device.id]?.let { (charge, charging) ->
                    " · $charge %" + if (charging) ", заряджається" else ""
                }.orEmpty()
                val address = remember(device.id) { connector.peerAddress(device.id)?.hostAddress?.let { " · $it" }.orEmpty() }
                ListRow(
                    Icons.Outlined.Laptop, device.name,
                    (if (chosen) "Обраний" else "Підключено") + address + battery,
                    tone = if (chosen) Tone.ACCENT else Tone.NEUTRAL,
                    status = LocalGlideColors.current.connectedDot,
                    highlighted = chosen
                ) {
                    if (onSelect != null && !chosen) SmallButton("Обрати") { onSelect(device.id) }
                    SmallButton("Роз’єднати") { connector.unpair(device.id); onPairingEvent(null) }
                }
            }
        }
        Spacer(Modifier.height(16.dp))
    }

    // Plain KDE Connect computers are seen but not offered: say so instead of staying silent.
    val refused = remember(pairingEvent, namesVersion) { connector.refusedPeerNames.toList() }

    // Paired but not reachable now (KDE Connect lists these too, and can forget them).
    var forgotten by remember { mutableIntStateOf(0) }
    val offlinePaired = remember(connected, pairingEvent, forgotten) {
        connector.pairedDevices().filter { paired -> connected.none { it.id == paired.id } }
    }
    if (offlinePaired.isNotEmpty()) {
        MicroLabel("Сполучені, недоступні")
        Spacer(Modifier.height(8.dp))
        Group {
            offlinePaired.forEach { device ->
                ListRow(Icons.Outlined.Laptop, device.name, "Не в мережі", tone = Tone.NEUTRAL) {
                    if (device.macs.isNotEmpty()) SmallButton("Увімкнути", tonal = true) { wakeDevice(context, connector, device.id) }
                    IconButton(onClick = { connector.forget(device.id); forgotten++ }, Modifier.size(40.dp)) {
                        Icon(Icons.Outlined.Close, "Забути «${device.name}»", Modifier.size(20.dp))
                    }
                }
            }
        }
        Spacer(Modifier.height(16.dp))
    }

    // Devices that can be paired: open links first, then anything discovery has seen.
    namesVersion // re-read names when discovery resolves them
    val connectedIds = connected.map { it.id }.toSet() + offlinePaired.map { it.id }
    val linked = GlideHub.availableDevices.filterNot { it.id in connectedIds }
    val linkedIds = linked.map { it.id }.toSet()
    val discovered = services.filterNot { it in connectedIds || it in linkedIds }.sorted()
        .map { id -> RemoteDevice(id, discovery.deviceName(id) ?: if (resolving) "Отримання відомостей…" else "Пристрій поблизу") }
    val candidates = linked + discovered
    Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        MicroLabel("Поблизу", Modifier.weight(1f))
        if (searching) StatusLine("Пошук…", LocalGlideColors.current.warn)
        else if (autoStart) GhostButton("Оновити", { startSearch() })
    }
    Spacer(Modifier.height(8.dp))
    when {
        permissionDenied -> InfoCard(Icons.Outlined.Info, "Немає доступу до локальної мережі", "Дозвольте доступ у налаштуваннях застосунку, щоб знайти пристрої.", warn = true)
        failed -> InfoCard(Icons.Outlined.Info, "Не вдалося розпочати пошук", "Перевірте підключення до мережі та спробуйте ще раз.", warn = true)
        candidates.isEmpty() && connected.isEmpty() -> InfoCard(
            Icons.Outlined.Devices,
            "Поки що немає пристроїв",
            if (searching) "Триває пошук у локальній мережі…" else "Почніть пошук пристроїв поблизу."
        )
        else -> {
            if (resolveFailed) {
                InfoCard(Icons.Outlined.Info, "Не вдалося отримати дані пристрою", "Спробуйте підключитися ще раз.", warn = true)
                Spacer(Modifier.height(10.dp))
            }
            if (candidates.isNotEmpty()) {
                val connecting = resolving || pairingEvent == PairingConnector.Event.Connecting
                Group {
                    candidates.forEach { device ->
                        val address = discovery.deviceHost(device.id) ?: connector.peerAddress(device.id)?.hostAddress
                        ListRow(Icons.Outlined.Laptop, device.name, address ?: "Glide Phone на комп’ютері", tone = Tone.ACCENT,
                            monoSubtitle = address != null) {
                            Button(
                                onClick = { connectTo(device.id) },
                                enabled = !connecting,
                                shape = ButtonShape,
                                contentPadding = PaddingValues(horizontal = 12.dp),
                                modifier = Modifier.heightIn(min = 36.dp)
                            ) {
                                if (connecting) {
                                    CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
                                    Spacer(Modifier.width(8.dp))
                                    Text("Підключення…", style = MaterialTheme.typography.bodyMedium)
                                } else {
                                    Text("Підключити", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
    if (refused.isNotEmpty()) {
        Spacer(Modifier.height(10.dp))
        InfoCard(Icons.Outlined.Info, "Знайдено KDE Connect: ${refused.joinToString()}",
            "Glide Phone з’єднується лише з glide-phone на комп’ютері. Для KDE Connect скористайтеся застосунком KDE Connect.", warn = true)
    }
}

@Composable
private fun PairingDialogs(
    connector: PairingConnector,
    pairingEvent: PairingConnector.Event?,
    showVerify: Boolean,
    showConnected: Boolean,
    onPairingEvent: (PairingConnector.Event?) -> Unit
) {
    (pairingEvent as? PairingConnector.Event.Verify)?.takeIf { showVerify }?.let { verification ->
        AlertDialog(
            onDismissRequest = { connector.cancel(); onPairingEvent(null) },
            icon = { Icon(Icons.Outlined.Shield, null, tint = MaterialTheme.colorScheme.primary) },
            title = { Text("Підтвердьте підключення") },
            text = {
                Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                    MicroLabel("Код сполучення")
                    Spacer(Modifier.height(8.dp))
                    Text(
                        verification.code,
                        fontSize = 34.sp,
                        fontFamily = MonoFamily,
                        fontWeight = FontWeight.Medium,
                        letterSpacing = 2.sp,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(Modifier.height(16.dp))
                    Text(
                        "Порівняйте код із пристроєм «${verification.name}» і підтвердьте сполучення на обох пристроях.",
                        textAlign = TextAlign.Center,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    connector.decide(verification.id, true)
                    onPairingEvent(PairingConnector.Event.Connecting)
                }) { Text("Код збігається") }
            },
            dismissButton = { TextButton(onClick = { connector.decide(verification.id, false); connector.cancel(); onPairingEvent(null) }) { Text("Скасувати") } }
        )
    }
    (pairingEvent as? PairingConnector.Event.Connected)?.takeIf { showConnected }?.let { connected ->
        var show by rememberSaveable(connected.id) { mutableStateOf(true) }
        if (show) {
            AlertDialog(
                onDismissRequest = { show = false },
                icon = { Icon(Icons.Outlined.CheckCircle, null, tint = LocalGlideColors.current.connectedDot) },
                title = { Text("Успішно підключено") },
                text = { Text("Пристрій «${connected.name}» підключено до Glide Phone.") },
                confirmButton = {
                    Button(onClick = { show = false }, shape = ButtonShape) { Text("Готово") }
                }
            )
        }
    }
}

// ---------------------------------------------------------------------------
// Settings tab
// ---------------------------------------------------------------------------

@Composable
private fun SettingsScreen(
    deviceName: String,
    onRename: (String) -> Unit,
    connector: PairingConnector,
    hasDevice: Boolean,
    onDetail: (Detail) -> Unit
) {
    val context = LocalContext.current
    var editing by rememberSaveable { mutableStateOf(false) }
    var draft by rememberSaveable { mutableStateOf("") }

    if (editing) {
        AlertDialog(
            onDismissRequest = { editing = false },
            title = { Text("Назва пристрою") },
            text = {
                Column {
                    OutlinedTextField(
                        value = draft,
                        onValueChange = { if (it.length <= 50) draft = it },
                        label = { Text("Назва") },
                        singleLine = true
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "Під цією назвою телефон бачать комп’ютери.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { onRename(draft.trim()); editing = false }, enabled = draft.isNotBlank()) { Text("Зберегти") }
            },
            dismissButton = { TextButton(onClick = { editing = false }) { Text("Скасувати") } }
        )
    }

    val connectedCount = GlideHub.connectedDevices.size
    val pairedCount = remember(connectedCount) { connector.pairedDevices().size }
    ScreenColumn {
        Text("Налаштування", style = MaterialTheme.typography.headlineLarge, color = MaterialTheme.colorScheme.onBackground,
            modifier = Modifier.padding(start = 4.dp, top = 8.dp, bottom = 12.dp))
        Group {
            FeatureNavRow(Icons.Outlined.Smartphone, deviceName, "Назва пристрою · ${Build.MODEL} · Android ${Build.VERSION.RELEASE}",
                tone = Tone.ACCENT, trailing = Icons.Outlined.Edit) {
                draft = deviceName
                editing = true
            }
        }

        GroupLabel("Підключення")
        Group {
            FeatureNavRow(Icons.Outlined.Devices, "Пристрої", "Підключено: $connectedCount · сполучено: $pairedCount") { onDetail(Detail.DEVICES) }
            FeatureNavRow(Icons.Outlined.Lan, "Мережа", "Пристрої за адресою, довірені мережі") { onDetail(Detail.NETWORK) }
            if (hasDevice) FeatureNavRow(Icons.Outlined.Extension, "Плагіни пристрою", "Які функції доступні обраному комп’ютеру") { onDetail(Detail.DEVICE_PLUGINS) }
        }

        GroupLabel("Обмін даними")
        Group {
            FeatureNavRow(Icons.Outlined.Tune, "Можливості", "Що синхронізувати з комп’ютером") { onDetail(Detail.SETTINGS) }
            FeatureNavRow(Icons.Outlined.Share, "Що отримує комп’ютер", "Сповіщення, буфер, контакти, SMS, дзвінки") { onDetail(Detail.SHARING) }
            FeatureNavRow(Icons.Outlined.Mouse, "Комп’ютер керує телефоном", "Миша, клавіатура, дії, файли") { onDetail(Detail.PHONE_CONTROL) }
            FeatureNavRow(Icons.Outlined.LocationOn, "Знайти телефон", "Мелодія, ліхтарик") { onDetail(Detail.RING) }
            FeatureNavRow(Icons.Outlined.BatteryChargingFull, "Заряд батареї", "Заряд телефону й комп’ютера") { onDetail(Detail.BATTERY) }
        }

        GroupLabel("Застосунок")
        Group {
            Row(Modifier.fillMaxWidth().rowSurface().heightIn(min = 56.dp).padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Тема", Modifier.padding(end = 12.dp), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                Segmented(
                    listOf(AppTheme.SYSTEM to "Як у системі", AppTheme.LIGHT to "Світла", AppTheme.DARK to "Темна"),
                    AppTheme.current(context), Modifier.weight(1f)
                ) { AppTheme.set(context, it) }
            }
            PersistentNotificationRow()
            FeatureNavRow(Icons.Outlined.Shield, "Приватність", "TLS, перевірка кодом, контакти") { onDetail(Detail.PRIVACY) }
            FeatureNavRow(Icons.Outlined.Info, "Про застосунок", "Інформація про Glide Phone") { onDetail(Detail.ABOUT) }
        }
    }
}

// ---------------------------------------------------------------------------
// Find my phone
// ---------------------------------------------------------------------------

/** Full-screen "phone is being looked for" state while the alarm rings. */
@Composable
private fun RingingScreen(from: String?, onStop: () -> Unit) {
    val context = LocalContext.current
    val flashlight = remember { SetupPreferences(context).findMyPhoneFlashlight }
    val danger = LocalGlideColors.current.onAlert
    Column(
        Modifier.fillMaxSize().background(MaterialTheme.colorScheme.inverseSurface).safeDrawingPadding().padding(horizontal = 24.dp, vertical = 40.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Spacer(Modifier.height(24.dp))
        Badge("Пошук телефону", danger = true)
        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
            Box(Modifier.size(248.dp).border(1.dp, danger, CircleShape), contentAlignment = Alignment.Center) {
                Box(Modifier.size(184.dp).border(2.dp, danger, CircleShape), contentAlignment = Alignment.Center) {
                    Box(Modifier.size(120.dp).background(danger, CircleShape), contentAlignment = Alignment.Center) {
                        Icon(Icons.Outlined.NotificationsActive, null, Modifier.size(48.dp), tint = Color.White)
                    }
                }
            }
        }
        Text("Телефон шукають", style = MaterialTheme.typography.displaySmall, color = MaterialTheme.colorScheme.inverseOnSurface, textAlign = TextAlign.Center)
        Spacer(Modifier.height(20.dp))
        Text(
            (from?.let { "«$it» увімкнув сигнал." } ?: "Комп’ютер надіслав запит на пошук телефону.") +
                " Звук грає, навіть коли телефон у беззвучному режимі" + if (flashlight) ", а спалах блимає." else ".",
            style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center,
            color = MaterialTheme.colorScheme.inverseOnSurface.copy(alpha = 0.72f)
        )
        Spacer(Modifier.height(28.dp))
        Button(
            onClick = onStop,
            modifier = Modifier.fillMaxWidth().heightIn(min = 64.dp),
            shape = MaterialTheme.shapes.medium
        ) {
            Icon(Icons.Outlined.Check, null, Modifier.size(24.dp))
            Spacer(Modifier.width(8.dp))
            Text("Знайшов", fontSize = 18.sp)
        }
    }
}

// ---------------------------------------------------------------------------
// Detail
// ---------------------------------------------------------------------------

@Composable
private fun DetailScreen(
    detail: Detail,
    connector: PairingConnector,
    isRinging: Boolean = false,
    onStopAlarm: () -> Unit = {},
    lastClipboard: String? = null,
    peerBattery: Pair<Int, Boolean>? = null,
    remoteCommands: List<PairingConnector.RemoteCommand> = emptyList(),
    deviceId: String? = null,
    deviceName: String,
    pairingEvent: PairingConnector.Event?,
    onSelectDevice: (String) -> Unit,
    onBack: () -> Unit,
    onDetail: (Detail) -> Unit,
    selectedFeatures: Set<String>,
    onFeatureChange: (String, Boolean) -> Unit,
    onAdvanced: () -> Unit = {}
) {
    val context = LocalContext.current
    Column(Modifier.fillMaxSize().safeDrawingPadding().widthIn(max = 560.dp)) {
        DetailTopBar(detail.title, onBack)
        Column(
            Modifier.fillMaxWidth().weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)
        ) {
            when (detail) {
                Detail.SETTINGS -> {
                    Body("Оберіть можливості, якими хочете користуватися при підключенні.")
                    Spacer(Modifier.height(16.dp))
                    FeatureToggleList(selectedFeatures, onFeatureChange)
                    Spacer(Modifier.height(16.dp))
                    val prefs = remember { SetupPreferences(context) }
                    var skipSensitive by remember { mutableStateOf(prefs.skipSensitiveClipboard) }
                    Group {
                        FeatureToggleRow(
                            Icons.Outlined.Shield, "Не надсилати паролі",
                            "Пропускати вміст буфера, позначений як конфіденційний",
                            skipSensitive
                        ) { prefs.skipSensitiveClipboard = it; skipSensitive = it }
                    }
                }
                Detail.ABOUT -> {
                    Body("Glide Phone з’єднує телефон із застосунком Phone Link / KDE Connect на комп’ютері.")
                    Spacer(Modifier.height(16.dp))
                    InfoCard(Icons.Outlined.Info, "Сумісність", "Підтримуються презентації, пошук пристроїв, обмін буфером, посиланнями, сповіщеннями та станом батареї.")
                }
                Detail.PRIVACY -> {
                    Body("Усі з’єднання шифруються через TLS із взаємною автентифікацією за локальними сертифікатами. Дані не надсилаються на сторонні сервери.")
                    Spacer(Modifier.height(16.dp))
                    InfoCard(Icons.Outlined.Shield, "Наскрізне шифрування", "Сполучення підтверджується кодом на обох пристроях перед обміном даними.")
                    Spacer(Modifier.height(20.dp))
                    SyncPrivacySection()
                }
                Detail.DEVICES -> DevicesScreen(deviceName, connector, pairingEvent, deviceId, onSelectDevice,
                    onAddByAddress = { onDetail(Detail.NETWORK) }) { GlideHub.pairingEvent = it }
                Detail.PRESENTER -> PresenterDetail(connector, selectedFeatures, onFeatureChange)
                Detail.REMOTE -> RemoteControlDetail(connector, deviceId, onDetail)
                Detail.TV -> {
                    NotConnectedNotice(connector)
                    TvRemote(connector, deviceId)
                    GroupLabel("Кнопки пульта")
                    BigscreenSettingsSection()
                }
                Detail.SHARING -> SharingDetail(connector, selectedFeatures, onFeatureChange, onDetail, onAdvanced)
                Detail.COMMANDS -> RunCommandDetail(connector, remoteCommands, deviceId)
                Detail.MEDIA -> {
                    MediaDetail(connector, deviceId)
                    Spacer(Modifier.height(20.dp))
                    VolumeDetail(connector, deviceId)
                    Spacer(Modifier.height(20.dp))
                    MicroLabel("Сповіщення плеєра")
                    Spacer(Modifier.height(8.dp))
                    MediaNotificationSettings()
                }
                Detail.DIGITIZER -> DigitizerDetail(connector)
                Detail.NETWORK -> NetworkDetail(connector)
                Detail.DEVICE_PLUGINS -> DevicePluginsDetail(connector, deviceId)
                Detail.PHONE_CONTROL -> PhoneControlDetail(connector, deviceId)
                Detail.RING -> RingDetail(context, connector, isRinging, onStopAlarm, selectedFeatures, onFeatureChange)
                Detail.CLIPBOARD -> ClipboardDetail(context, connector, lastClipboard, selectedFeatures, onFeatureChange)
                Detail.FILES -> FilesDetail(selectedFeatures, onFeatureChange)
                Detail.COMPUTER_FILES -> ComputerFilesSection(connector)
                Detail.NOTIFICATIONS -> {
                    val feature = features.first { it.detail == detail }
                    NotificationAccessControl(
                        enabled = feature.id in selectedFeatures,
                        connected = connector.online,
                        supported = connector.supportsNotifications
                    )
                    Spacer(Modifier.height(16.dp))
                    Group {
                        FeatureToggleRow(feature.icon, feature.title, feature.description, feature.id in selectedFeatures) { onFeatureChange(feature.id, it) }
                    }
                    GroupLabel("Програми")
                    NotificationFilterSection()
                }
                Detail.BATTERY -> BatteryDetail(connector, peerBattery, selectedFeatures, onFeatureChange)
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
internal fun NotConnectedNotice(connector: PairingConnector?) {
    if (connector?.online != true) {
        InfoCard(Icons.Outlined.Info, "Комп’ютер не підключено", "Підключіть комп’ютер у «Пристроях», щоб надсилати команди.", warn = true)
        Spacer(Modifier.height(16.dp))
    }
}

@Composable
private fun ColumnScope.PresenterDetail(
    connector: PairingConnector?,
    selectedFeatures: Set<String>,
    onFeatureChange: (String, Boolean) -> Unit
) {
    val feature = features.first { it.detail == Detail.PRESENTER }
    NotConnectedNotice(connector)
    Box(
        Modifier
            .fillMaxWidth()
            .height(220.dp)
            .background(LocalGlideColors.current.tonal, MaterialTheme.shapes.medium)
            .border(1.dp, LocalGlideColors.current.cardBorder, MaterialTheme.shapes.medium)
            .pointerInput(Unit) {
                detectDragGestures(
                    onDragEnd = { connector?.sendPresenterStop() },
                    onDragCancel = { connector?.sendPresenterStop() }
                ) { change, drag ->
                    change.consume()
                    // The computer adds fractions of its screen width.
                    connector?.sendPresenterMove(drag.x / size.width, drag.y / size.width)
                }
            },
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.size(88.dp).background(LocalGlideColors.current.alertContainer, CircleShape), contentAlignment = Alignment.Center) {
                Box(Modifier.size(28.dp).background(LocalGlideColors.current.onAlert, CircleShape))
            }
            Spacer(Modifier.height(14.dp))
            Text("Сенсорна зона указки", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
            Caption("Торкніться та рухайте пальцем — точка рухається по екрану комп’ютера", textAlign = TextAlign.Center,
                modifier = Modifier.widthIn(max = 240.dp))
        }
    }
    Spacer(Modifier.height(12.dp))
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FilledTonalButton(
            onClick = { connector?.sendPresenterSpecialKey(ProtocolPackets.KEY_PREV_SLIDE) },
            modifier = Modifier.weight(1f).height(88.dp),
            shape = ButtonShape,
            colors = ButtonDefaults.filledTonalButtonColors(containerColor = LocalGlideColors.current.fill, contentColor = MaterialTheme.colorScheme.onSurface)
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(Icons.AutoMirrored.Outlined.KeyboardArrowLeft, null)
                Text("Попередній")
            }
        }
        Button(
            onClick = { connector?.sendPresenterSpecialKey(ProtocolPackets.KEY_NEXT_SLIDE) },
            modifier = Modifier.weight(1f).height(88.dp),
            shape = ButtonShape
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, null)
                Text("Наступний")
            }
        }
    }
    Spacer(Modifier.height(8.dp))
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        KeyButton("F5", Modifier.weight(1f)) { connector?.sendPresenterSpecialKey(ProtocolPackets.KEY_START) }
        KeyButton("Esc", Modifier.weight(1f)) { connector?.sendPresenterSpecialKey(ProtocolPackets.KEY_EXIT) }
        KeyButton("Зум +", Modifier.weight(1f)) { connector?.sendPresenterKey("+", ctrl = true) }
        KeyButton("Зум −", Modifier.weight(1f)) { connector?.sendPresenterKey("-", ctrl = true) }
    }
    PresenterVolumeKeys(connector)
    GhostButton("Скинути указку", { connector?.sendPresenterStop() }, Modifier.align(Alignment.CenterHorizontally))
    Spacer(Modifier.height(12.dp))
    GyroscopePointerControl(connector, feature.id in selectedFeatures)
    Spacer(Modifier.height(16.dp))
    Group {
        FeatureToggleRow(feature.icon, feature.title, feature.description, feature.id in selectedFeatures) { onFeatureChange(feature.id, it) }
    }
}

@Composable
private fun ColumnScope.RunCommandDetail(connector: PairingConnector?, commands: List<PairingConnector.RemoteCommand>, deviceId: String?) {
    LaunchedEffect(connector?.online) { if (connector?.online == true) connector.requestCommands() }
    val output = deviceId?.let { GlideHub.commandOutput[it] }.orEmpty()
    val running = output.any { it.status == PairingConnector.CommandStatus.RUNNING }
    val canAdd = deviceId != null && deviceId in GlideHub.canAddCommand
    val context = LocalContext.current
    Body("Запускайте команди, налаштовані на комп’ютері. Вивід приходить наживо.")
    Spacer(Modifier.height(16.dp))
    NotConnectedNotice(connector)
    SectionHeader("Доступні команди", "Оновити".takeIf { connector?.online == true }) { connector?.requestCommands() }
    Spacer(Modifier.height(8.dp))
    if (commands.isEmpty()) {
        InfoCard(Icons.Outlined.Terminal, "Немає команд", "Додайте команди в налаштуваннях KDE Connect або Glide Phone на комп’ютері.")
    } else {
        Group {
            commands.forEach { cmd ->
                ListRow(
                    Icons.Outlined.Terminal, cmd.name.ifBlank { "Команда" }, cmd.command.ifBlank { "Виконати на комп’ютері" },
                    tone = Tone.NEUTRAL, monoSubtitle = cmd.command.isNotBlank()
                ) {
                    // RunCommandActivity "copy URL": for NFC tags, automation apps, etc.
                    if (deviceId != null) {
                        IconButton(onClick = {
                            context.getSystemService(ClipboardManager::class.java)?.setPrimaryClip(
                                ClipData.newPlainText("Command", RunCommandUrlActivity.url(deviceId, cmd.key)))
                            toast(context, "Посилання на команду скопійовано")
                        }, Modifier.size(40.dp)) { Icon(Icons.Outlined.Link, "Копіювати посилання на ${cmd.name}", Modifier.size(20.dp)) }
                    }
                    FilledTonalIconButton(
                        onClick = { connector?.sendRunCommandRequest(cmd.key) },
                        colors = IconButtonDefaults.filledTonalIconButtonColors(containerColor = LocalGlideColors.current.fill)
                    ) { Icon(Icons.Outlined.PlayArrow, "Виконати «${cmd.name}»") }
                }
            }
        }
    }
    if (canAdd) {
        Spacer(Modifier.height(8.dp))
        GhostButton("Додати команду на комп’ютері", { connector?.sendRunCommandSetup() })
    }
    if (output.isNotEmpty()) {
        Spacer(Modifier.height(20.dp))
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            SectionLabel("Вивід")
            Spacer(Modifier.weight(1f))
            if (running) {
                FilledTonalButton(
                    onClick = { connector?.sendRunCommandStop() }, shape = ButtonShape,
                    colors = ButtonDefaults.filledTonalButtonColors(containerColor = LocalGlideColors.current.alertContainer, contentColor = LocalGlideColors.current.onAlert)
                ) {
                    Icon(Icons.Outlined.Stop, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Зупинити")
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        val glide = LocalGlideColors.current
        Column(
            Modifier.fillMaxWidth()
                .background(glide.termBg, MaterialTheme.shapes.medium)
                .border(1.dp, glide.cardBorder, MaterialTheme.shapes.medium)
                .padding(horizontal = 14.dp, vertical = 12.dp)
        ) {
            output.takeLast(200).forEach { line ->
                val color = when (line.status) {
                    PairingConnector.CommandStatus.STDERR, PairingConnector.CommandStatus.FAILED -> MaterialTheme.colorScheme.error
                    PairingConnector.CommandStatus.SUCCESSFUL -> glide.connectedDot
                    PairingConnector.CommandStatus.RUNNING -> glide.termAccent
                    PairingConnector.CommandStatus.STDOUT -> glide.termFg
                }
                val suffix = when (line.status) {
                    PairingConnector.CommandStatus.RUNNING -> "  …"
                    PairingConnector.CommandStatus.SUCCESSFUL -> "  ✓"
                    PairingConnector.CommandStatus.FAILED -> "  ✗"
                    else -> ""
                }
                Text(line.text + suffix, color = color, fontFamily = MonoFamily, fontSize = 12.5.sp, lineHeight = 19.sp)
            }
        }
    }
}

@Composable
private fun ColumnScope.RemoteControlDetail(connector: PairingConnector?, deviceId: String?, onDetail: (Detail) -> Unit) {
    val context = LocalContext.current
    var typed by rememberSaveable { mutableStateOf("") }
    NotConnectedNotice(connector)
    val mousepad = remember { MousepadSettings(context) }
    // MousePadPlugin.getUiButtons: a TV peer also gets the Bigscreen remote.
    val isTv = remember(deviceId) { connector?.pairedDevices()?.firstOrNull { it.id == deviceId }?.type == "tv" }
    if (isTv) {
        Group { FeatureNavRow(Icons.Outlined.Tv, "Пульт для ТБ", "Стрілки, «Назад», голос", tone = Tone.ACCENT) { onDetail(Detail.TV) } }
        Spacer(Modifier.height(12.dp))
        if (BigscreenSettings(context).hideMouseInput) return
    }
    val hasGyro = remember {
        context.getSystemService(android.hardware.SensorManager::class.java)
            ?.getDefaultSensor(android.hardware.Sensor.TYPE_GYROSCOPE) != null
    }
    var gyro by remember { mutableStateOf(mousepad.gyroMouse) }
    if (hasGyro) {
        Segmented(listOf(false to "Пальцем", true to "Гіроскопом"), gyro, Modifier.fillMaxWidth()) {
            mousepad.gyroMouse = it; gyro = it
        }
        Spacer(Modifier.height(12.dp))
    }
    Row(Modifier.fillMaxWidth().height(260.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        key(gyro) {
            TouchpadSurface(
                connector,
                Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .background(LocalGlideColors.current.tonal, MaterialTheme.shapes.medium)
                    .border(1.dp, LocalGlideColors.current.cardBorder, MaterialTheme.shapes.medium)
            ) {
                Column(Modifier.align(Alignment.Center).padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(Icons.Outlined.TouchApp, null, Modifier.size(32.dp), tint = LocalGlideColors.current.fgMuted)
                    Spacer(Modifier.height(8.dp))
                    Text(
                        if (mousepad.doubleTapDrag)
                            "Торкання — клік, два пальці — правий клік і прокрутка, три — середній, подвійне торкання й ведення — перетягування"
                        else
                            "Торкання — клік, два пальці — правий клік і прокрутка, три — середній, утримання — перетягування",
                        style = MaterialTheme.typography.bodySmall, color = LocalGlideColors.current.fgMuted, textAlign = TextAlign.Center
                    )
                }
            }
        }
        Column(
            Modifier
                .width(44.dp)
                .fillMaxHeight()
                .background(LocalGlideColors.current.tonal, MaterialTheme.shapes.medium)
                .border(1.dp, LocalGlideColors.current.cardBorder, MaterialTheme.shapes.medium)
                .semantics { contentDescription = "Прокрутка" }
                .pointerInput(Unit) {
                    detectDragGestures { change, drag ->
                        change.consume()
                        // Same sign as KDE Connect's two-finger scroll: finger up scrolls down.
                        val direction = if (mousepad.invertScroll) -1 else 1
                        connector?.sendMouseScroll(0f, -drag.y * direction)
                    }
                }
                .padding(vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Icon(Icons.Outlined.KeyboardArrowUp, null, tint = LocalGlideColors.current.fgMuted)
            Icon(Icons.Outlined.UnfoldMore, null, tint = LocalGlideColors.current.fgMuted)
            Icon(Icons.Outlined.KeyboardArrowDown, null, tint = LocalGlideColors.current.fgMuted)
        }
    }
    if (mousepad.mouseButtons) {
        Spacer(Modifier.height(8.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            KeyButton("Лівий", Modifier.weight(1f), mono = false) { connector?.sendMouseClick("left") }
            KeyButton("Середній", Modifier.weight(1f), mono = false) { connector?.sendMouseClick("middle") }
            KeyButton("Правий", Modifier.weight(1f), mono = false) { connector?.sendMouseClick("right") }
        }
    }
    // Ctrl and Alt latch for the next key or typed text, like sticky keys (Ctrl+Alt+Del included).
    var ctrl by rememberSaveable { mutableStateOf(false) }
    var alt by rememberSaveable { mutableStateOf(false) }
    val key: (Int) -> Unit = { code -> connector?.sendSpecialKey(code, ctrl, alt); ctrl = false; alt = false }
    Spacer(Modifier.height(8.dp))
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        KeyButton("Esc", Modifier.weight(1f)) { key(ProtocolPackets.KEY_ESCAPE) }
        KeyButton("Tab", Modifier.weight(1f)) { key(ProtocolPackets.KEY_TAB) }
        KeyButton("Super", Modifier.weight(1f)) { connector?.sendSuperKey() }
        KeyButton("←", Modifier.weight(1f), "Ліворуч") { key(ProtocolPackets.KEY_LEFT) }
        KeyButton("↑", Modifier.weight(1f), "Вгору") { key(ProtocolPackets.KEY_UP) }
        KeyButton("→", Modifier.weight(1f), "Праворуч") { key(ProtocolPackets.KEY_RIGHT) }
    }
    Spacer(Modifier.height(6.dp))
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        KeyButton("Ctrl", Modifier.weight(1f), selected = ctrl) { ctrl = !ctrl }
        KeyButton("Alt", Modifier.weight(1f), selected = alt) { alt = !alt }
        KeyButton("Del", Modifier.weight(1f), "Delete") { key(ProtocolPackets.KEY_DELETE) }
        KeyButton("⌫", Modifier.weight(1f), "Backspace") { key(ProtocolPackets.KEY_BACKSPACE) }
        KeyButton("↓", Modifier.weight(1f), "Вниз") { key(ProtocolPackets.KEY_DOWN) }
        KeyButton("Enter", Modifier.weight(1f)) { key(ProtocolPackets.KEY_ENTER) }
    }
    if (deviceId != null && deviceId in GlideHub.keyboardDisabled) {
        Spacer(Modifier.height(16.dp))
        InfoCard(Icons.Outlined.Keyboard, "Клавіатура недоступна", "Комп’ютер повідомив, що введення з клавіатури зараз вимкнене.", warn = true)
        return
    }
    Spacer(Modifier.height(12.dp))
    Row(verticalAlignment = Alignment.CenterVertically) {
        OutlinedTextField(
            value = typed,
            onValueChange = { typed = it },
            modifier = Modifier.weight(1f),
            placeholder = { Text("Текст для введення") },
            leadingIcon = { Icon(Icons.Outlined.Keyboard, null) },
            singleLine = true
        )
        Spacer(Modifier.width(8.dp))
        FilledIconButton(
            onClick = {
                // With Ctrl/Alt latched the text is a shortcut (Ctrl+T), sent by key position.
                val sent = if (ctrl || alt) connector?.sendPresenterKey(typed, ctrl, alt) == true else connector?.sendType(typed) == true
                if (sent) { typed = ""; ctrl = false; alt = false }
            },
            enabled = typed.isNotEmpty() && connector?.online == true,
            modifier = Modifier.size(48.dp)
        ) { Icon(Icons.AutoMirrored.Outlined.Send, "Надрукувати") }
    }
    Spacer(Modifier.height(16.dp))
    var showSettings by rememberSaveable { mutableStateOf(false) }
    GhostButton(if (showSettings) "Сховати налаштування тачпада" else "Налаштування тачпада", { showSettings = !showSettings })
    if (showSettings) MousepadSettingsSection()
}

@Composable
private fun ColumnScope.RingDetail(
    context: Context,
    connector: PairingConnector?,
    isRinging: Boolean,
    onStopAlarm: () -> Unit,
    selectedFeatures: Set<String>,
    onFeatureChange: (String, Boolean) -> Unit
) {
    val feature = features.first { it.detail == Detail.RING }
    var testingAlarm by remember { mutableStateOf(false) }
    DisposableEffect(Unit) { onDispose { if (testingAlarm) AlarmPlayer.stop() } }
    Body("Знайдіть телефон або комп’ютер за допомогою гучного звукового сигналу.")
    Spacer(Modifier.height(16.dp))
    NotConnectedNotice(connector)
    PrimaryButton("Увімкнути дзвінок на комп’ютері", { connector?.sendRing() }, leadingIcon = Icons.Outlined.PhonelinkRing)
    Spacer(Modifier.height(8.dp))
    OutlineButton(
        if (isRinging || testingAlarm) "Зупинити сигнал на телефоні" else "Тестовий дзвінок на цьому телефоні",
        {
            if (isRinging || testingAlarm) {
                onStopAlarm(); testingAlarm = false
            } else {
                AlarmPlayer.start(context); testingAlarm = AlarmPlayer.isPlaying
            }
        },
        Modifier.fillMaxWidth()
    )
    Spacer(Modifier.height(20.dp))
    val prefs = remember { SetupPreferences(context) }
    var ringtone by remember { mutableStateOf(prefs.findMyPhoneRingtone) }
    var flashlight by remember { mutableStateOf(prefs.findMyPhoneFlashlight) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        @Suppress("DEPRECATION")
        val uri = result.data?.getParcelableExtra<android.net.Uri>(android.media.RingtoneManager.EXTRA_RINGTONE_PICKED_URI)
        if (result.resultCode == android.app.Activity.RESULT_OK) {
            prefs.findMyPhoneRingtone = uri?.toString()
            ringtone = prefs.findMyPhoneRingtone
        }
    }
    val ringtoneName = remember(ringtone) {
        runCatching {
            android.media.RingtoneManager.getRingtone(context, ringtone?.let(android.net.Uri::parse) ?: android.provider.Settings.System.DEFAULT_RINGTONE_URI)
                ?.getTitle(context)
        }.getOrNull() ?: "Типова мелодія"
    }
    Group {
        FeatureNavRow(Icons.Outlined.NotificationsActive, "Мелодія", ringtoneName) {
            picker.launch(Intent(android.media.RingtoneManager.ACTION_RINGTONE_PICKER)
                .putExtra(android.media.RingtoneManager.EXTRA_RINGTONE_TYPE, android.media.RingtoneManager.TYPE_ALL)
                .putExtra(android.media.RingtoneManager.EXTRA_RINGTONE_SHOW_DEFAULT, true)
                .putExtra(android.media.RingtoneManager.EXTRA_RINGTONE_EXISTING_URI, ringtone?.let(android.net.Uri::parse)))
        }
        FeatureToggleRow(Icons.Outlined.Lightbulb, "Блимати ліхтариком", "Під час дзвінка вмикати й вимикати спалах", flashlight) {
            prefs.findMyPhoneFlashlight = it; flashlight = it
        }
        FeatureToggleRow(feature.icon, feature.title, feature.description, feature.id in selectedFeatures) { onFeatureChange(feature.id, it) }
    }
}

@Composable
private fun ColumnScope.ClipboardDetail(
    context: Context,
    connector: PairingConnector?,
    lastClipboard: String?,
    selectedFeatures: Set<String>,
    onFeatureChange: (String, Boolean) -> Unit
) {
    val feature = features.first { it.detail == Detail.CLIPBOARD }
    var textToSend by rememberSaveable { mutableStateOf("") }
    Body("Обмінюйтеся скопійованим текстом між телефоном і комп’ютером.")
    Spacer(Modifier.height(16.dp))
    NotConnectedNotice(connector)
    SectionLabel("Надіслати в буфер комп’ютера")
    Spacer(Modifier.height(8.dp))
    OutlinedTextField(
        value = textToSend,
        onValueChange = { textToSend = it },
        modifier = Modifier.fillMaxWidth(),
        label = { Text("Введіть текст") },
        minLines = 3
    )
    Spacer(Modifier.height(8.dp))
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Button(
            onClick = { if (connector?.sendClipboard(textToSend) == true) textToSend = "" },
            enabled = textToSend.isNotBlank() && connector?.online == true && FeatureId.CLIPBOARD.key in selectedFeatures,
            modifier = Modifier.weight(1f).heightIn(min = 48.dp),
            shape = ButtonShape
        ) { Text("Надіслати") }
        OutlineButton("Скопійоване зараз", {
            val clip = (context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager)
                ?.primaryClip?.getItemAt(0)?.text?.toString()
            if (!clip.isNullOrEmpty()) connector?.sendClipboard(clip)
        }, Modifier.weight(1f))
    }
    Spacer(Modifier.height(20.dp))
    SectionLabel("Останнє з комп’ютера")
    Spacer(Modifier.height(8.dp))
    if (lastClipboard.isNullOrBlank()) {
        InfoCard(Icons.Outlined.ContentPaste, "Буфер обміну порожній", "Скопіюйте текст на комп’ютері — він з’явиться тут автоматично.")
    } else {
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp)) {
                Text(lastClipboard, color = MaterialTheme.colorScheme.onSurface)
                Spacer(Modifier.height(10.dp))
                OutlineButton("Скопіювати на телефон", {
                    (context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager)
                        ?.setPrimaryClip(ClipData.newPlainText("Glide Phone", lastClipboard))
                })
            }
        }
    }
    Spacer(Modifier.height(20.dp))
    Group {
        FeatureToggleRow(feature.icon, feature.title, feature.description, feature.id in selectedFeatures) { onFeatureChange(feature.id, it) }
    }
}

/** Glide only: browse the computer's home folder and download files from it. */
@Composable
private fun ComputerFilesSection(connector: PairingConnector) {
    val listing = GlideHub.computerFiles
    var fetching by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(Unit) { if (listing == null) connector.requestComputerFiles("") }
    if (listing == null) {
        TonalButton("Переглянути файли комп’ютера", { connector.requestComputerFiles("") }, leadingIcon = Icons.Outlined.Folder)
        return
    }
    when (listing.error) {
        "off" -> {
            InfoCard(Icons.Outlined.Info, "Вимкнено на комп’ютері",
                "Увімкніть у Glide Phone на комп’ютері: «Керувати телефоном» → «Файли комп’ютера на телефоні».", warn = true)
            Spacer(Modifier.height(8.dp))
            TonalButton("Спробувати ще", { connector.requestComputerFiles(listing.path) })
            return
        }
        null -> Unit
        else -> {
            InfoCard(Icons.Outlined.Info, "Не вдалося відкрити", "Цієї теки немає або її не можна прочитати.", warn = true)
            Spacer(Modifier.height(8.dp))
        }
    }
    val path = listing.path
    val crumbs = UiFormat.breadcrumbs(path)
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), verticalAlignment = Alignment.CenterVertically) {
        crumbs.forEachIndexed { i, (label, target) ->
            if (i > 0) Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, null, Modifier.size(16.dp), tint = LocalGlideColors.current.fgMuted)
            val last = i == crumbs.lastIndex
            FilterChip(
                selected = last,
                onClick = { if (!last) connector.requestComputerFiles(target) },
                label = { Text(label, maxLines = 1) },
                leadingIcon = if (i == 0) { { Icon(Icons.Outlined.Home, null, Modifier.size(18.dp)) } } else null,
                shape = ButtonShape
            )
        }
    }
    Spacer(Modifier.height(8.dp))
    Group {
        if (path.isNotEmpty()) {
            FeatureNavRow(Icons.Outlined.ArrowUpward, "Вгору", "..", tone = Tone.NEUTRAL) {
                connector.requestComputerFiles(path.substringBeforeLast('/', ""))
            }
        }
        listing.entries.forEach { entry ->
            val child = if (path.isEmpty()) entry.name else "$path/${entry.name}"
            if (entry.dir) {
                FeatureNavRow(Icons.Outlined.Folder, entry.name, "Тека") { connector.requestComputerFiles(child) }
            } else {
                val subtitle = if (fetching == child) "Завантажується в «Завантаження»…"
                    else android.text.format.Formatter.formatShortFileSize(LocalContext.current, entry.size)
                ListRow(Icons.Outlined.Description, entry.name, subtitle, tone = Tone.NEUTRAL, singleLineTitle = true) {
                    IconButton(onClick = { if (connector.requestComputerFiles(child, fetch = true)) fetching = child }, Modifier.size(40.dp)) {
                        Icon(Icons.Outlined.Download, "Завантажити «${entry.name}»", Modifier.size(20.dp))
                    }
                }
            }
        }
        if (listing.entries.isEmpty()) {
            Text("Порожня тека", Modifier.padding(16.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
    Spacer(Modifier.height(16.dp))
    InfoCard(Icons.Outlined.Info, "Лише домашня тека",
        "Доступ вмикається на комп’ютері: «Керувати телефоном» → «Файли комп’ютера на телефоні».")
}

@Composable
private fun ColumnScope.FilesDetail(
    selectedFeatures: Set<String>,
    onFeatureChange: (String, Boolean) -> Unit
) {
    val feature = features.first { it.detail == Detail.FILES }
    Body("Файли, посилання й нотатки між телефоном і комп’ютером.")
    Spacer(Modifier.height(16.dp))
    Group {
        FeatureToggleRow(feature.icon, feature.title, feature.description, feature.id in selectedFeatures) { onFeatureChange(feature.id, it) }
    }
    GroupLabel("Отримані файли")
    ShareSettingsSection()
}

@Composable
private fun ColumnScope.BatteryDetail(
    connector: PairingConnector?,
    peerBattery: Pair<Int, Boolean>?,
    selectedFeatures: Set<String>,
    onFeatureChange: (String, Boolean) -> Unit
) {
    val feature = features.first { it.detail == Detail.BATTERY }
    val localBattery = phoneBattery()
    Body("Відстежуйте стан заряду телефону та комп’ютера.")
    Spacer(Modifier.height(16.dp))
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        if (peerBattery != null) BatteryStat("Підключений комп’ютер", peerBattery.first, peerBattery.second, Modifier.weight(1f))
        if (localBattery != null) BatteryStat("Цей телефон", localBattery.charge, localBattery.charging, Modifier.weight(1f))
    }
    if (peerBattery == null) {
        Spacer(Modifier.height(8.dp))
        InfoCard(
            Icons.Outlined.Laptop,
            "Підключений комп’ютер",
            if (connector?.online == true) "Дані очікуються від комп’ютера." else "Комп’ютер не підключено."
        )
    }
    Spacer(Modifier.height(16.dp))
    PrimaryButton("Оновити заряд телефону на комп’ютері", { connector?.sendBattery() }, leadingIcon = Icons.Outlined.Bolt)
    Spacer(Modifier.height(16.dp))
    Group {
        FeatureToggleRow(feature.icon, feature.title, feature.description, feature.id in selectedFeatures) { onFeatureChange(feature.id, it) }
    }
}

// ---------------------------------------------------------------------------
// Reusable building blocks (Meridian at touch size: rows 56, buttons 48)
// ---------------------------------------------------------------------------

@Composable
private fun ScreenColumn(content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxHeight()
            .widthIn(max = 560.dp)
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp)
            .padding(bottom = 24.dp),
        content = content
    )
}

/** Tab title with the selected computer's status under it. */
@Composable
private fun TabHeader(title: String, device: RemoteDevice?) {
    Column(Modifier.padding(start = 4.dp, end = 4.dp, top = 8.dp, bottom = 16.dp)) {
        Text(title, style = MaterialTheme.typography.headlineLarge, color = MaterialTheme.colorScheme.onBackground)
        if (device != null) StatusLine(device.name, LocalGlideColors.current.connectedDot)
        else StatusLine("Комп’ютер не підключено", LocalGlideColors.current.fgMuted)
    }
}

@Composable
private fun StatusLine(text: String, dot: Color) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(8.dp).background(dot, CircleShape))
        Spacer(Modifier.width(6.dp))
        Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun StepBars(current: Int, total: Int, modifier: Modifier = Modifier) {
    Row(modifier.semantics { contentDescription = "Крок $current з $total" }, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        repeat(total) { index ->
            Box(
                Modifier.weight(1f).height(4.dp).background(
                    if (index < current) MaterialTheme.colorScheme.primary else LocalGlideColors.current.fill.copy(alpha = 0.10f), RoundedCornerShape(2.dp)
                )
            )
        }
    }
}

@Composable
private fun StepHeader(current: Int, total: Int, onBack: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().height(56.dp).padding(horizontal = 8.dp)) {
        IconButton(onClick = onBack, modifier = Modifier.semantics { contentDescription = "Назад" }) {
            Icon(Icons.AutoMirrored.Outlined.ArrowBack, null, tint = MaterialTheme.colorScheme.onBackground)
        }
        StepBars(current, total, Modifier.weight(1f).padding(horizontal = 12.dp))
        Text("$current/$total", fontFamily = MonoFamily, style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(end = 12.dp))
    }
}

@Composable
private fun DetailTopBar(title: String, onBack: () -> Unit) {
    Row(Modifier.fillMaxWidth().height(56.dp).padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = onBack, modifier = Modifier.semantics { contentDescription = "Назад" }) {
            Icon(Icons.AutoMirrored.Outlined.ArrowBack, null, tint = MaterialTheme.colorScheme.onBackground)
        }
        Text(
            title,
            fontSize = 17.sp, lineHeight = 24.sp, fontWeight = FontWeight(630),
            color = MaterialTheme.colorScheme.onBackground,
            maxLines = 1, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(start = 4.dp)
        )
    }
}

@Composable
internal fun Body(text: String) {
    Text(text, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(horizontal = 4.dp))
}

@Composable
internal fun Caption(text: String, modifier: Modifier = Modifier, textAlign: TextAlign? = null) {
    Text(text, modifier, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = textAlign)
}

/** Section header (sec-h): 15 px semibold. */
@Composable
internal fun SectionLabel(text: String) {
    Text(text, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onBackground, modifier = Modifier.padding(horizontal = 4.dp))
}

@Composable
private fun SectionHeader(title: String, action: String? = null, onAction: () -> Unit = {}) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.weight(1f)) { SectionLabel(title) }
        if (action != null) {
            TextButton(onClick = onAction, contentPadding = PaddingValues(horizontal = 8.dp)) {
                Text(action, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
            }
        }
    }
}

/** Uppercase group label (MICRO). */
@Composable
internal fun MicroLabel(text: String, modifier: Modifier = Modifier) {
    Text(text.uppercase(), modifier.padding(horizontal = 4.dp), style = MaterialTheme.typography.labelSmall, color = LocalGlideColors.current.fgMuted)
}

@Composable
internal fun GroupLabel(text: String) {
    Spacer(Modifier.height(16.dp))
    MicroLabel(text)
    Spacer(Modifier.height(8.dp))
}

@Composable
internal fun Badge(text: String, danger: Boolean = false) {
    val glide = LocalGlideColors.current
    Text(
        text.uppercase(),
        Modifier
            .background(if (danger) glide.alertContainer else glide.connectedContainer, CircleShape)
            .padding(horizontal = 8.dp, vertical = 3.dp),
        style = MaterialTheme.typography.labelSmall,
        color = if (danger) glide.onAlert else glide.onConnected
    )
}

@Composable
private fun Meter(fraction: Float, color: Color = MaterialTheme.colorScheme.primary) {
    Box(Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(4.dp)).background(LocalGlideColors.current.fill.copy(alpha = 0.10f))) {
        Box(Modifier.fillMaxWidth(fraction.coerceIn(0f, 1f)).fillMaxHeight().background(color, RoundedCornerShape(4.dp)))
    }
}

/** Meridian segmented control: a filled track with a raised thumb. */
@Composable
internal fun <T> Segmented(options: List<Pair<T, String>>, selected: T, modifier: Modifier = Modifier, onSelect: (T) -> Unit) {
    Row(
        modifier.background(LocalGlideColors.current.fill, MaterialTheme.shapes.small).padding(2.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        options.forEach { (value, label) ->
            val on = value == selected
            Box(
                Modifier
                    .weight(1f)
                    .heightIn(min = 40.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(if (on) LocalGlideColors.current.segmentThumb else Color.Transparent)
                    .selectable(selected = on, role = Role.RadioButton) { onSelect(value) }
                    .padding(horizontal = 8.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(label, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    color = if (on) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun PrimaryButton(
    text: String,
    onClick: () -> Unit,
    enabled: Boolean = true,
    leadingIcon: ImageVector? = null,
    trailingIcon: ImageVector? = null
) {
    Button(
        onClick = onClick,
        enabled = enabled,
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
        shape = ButtonShape
    ) {
        if (leadingIcon != null) {
            Icon(leadingIcon, null, Modifier.size(20.dp))
            Spacer(Modifier.width(8.dp))
        }
        Text(text, style = MaterialTheme.typography.labelLarge)
        if (trailingIcon != null) {
            Spacer(Modifier.width(8.dp))
            Icon(trailingIcon, null, Modifier.size(20.dp))
        }
    }
}

@Composable
private fun TonalButton(text: String, onClick: () -> Unit, leadingIcon: ImageVector? = null) {
    FilledTonalButton(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
        shape = ButtonShape,
        colors = ButtonDefaults.filledTonalButtonColors(
            containerColor = MaterialTheme.colorScheme.primaryContainer,
            contentColor = MaterialTheme.colorScheme.onPrimaryContainer
        )
    ) {
        if (leadingIcon != null) {
            Icon(leadingIcon, null, Modifier.size(20.dp))
            Spacer(Modifier.width(8.dp))
        }
        Text(text, style = MaterialTheme.typography.labelLarge)
    }
}

@Composable
internal fun OutlineButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) {
    OutlinedButton(onClick = onClick, modifier.heightIn(min = 48.dp), enabled = enabled, shape = ButtonShape) {
        Text(text, style = MaterialTheme.typography.labelLarge, color = if (enabled) MaterialTheme.colorScheme.onSurface else Color.Unspecified,
            maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
internal fun GhostButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    TextButton(onClick = onClick, modifier.heightIn(min = 48.dp), shape = ButtonShape) {
        Text(text, style = MaterialTheme.typography.labelLarge)
    }
}

/** Compact in-row button (m-btn sm): ghost by default, tonal for the row's action. */
@Composable
internal fun SmallButton(text: String, tonal: Boolean = false, enabled: Boolean = true, onClick: () -> Unit) {
    val padding = PaddingValues(horizontal = 12.dp)
    val modifier = Modifier.heightIn(min = 36.dp)
    if (tonal) {
        FilledTonalButton(onClick = onClick, modifier, enabled = enabled, shape = ButtonShape, contentPadding = padding,
            colors = ButtonDefaults.filledTonalButtonColors(containerColor = MaterialTheme.colorScheme.primaryContainer, contentColor = MaterialTheme.colorScheme.onPrimaryContainer)
        ) { Text(text, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium) }
    } else {
        TextButton(onClick = onClick, modifier, enabled = enabled, shape = ButtonShape, contentPadding = padding) {
            Text(text, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
        }
    }
}

/** A keyboard key: bordered, monospace label. */
@Composable
internal fun KeyButton(label: String, modifier: Modifier = Modifier, description: String? = null, mono: Boolean = true,
                       selected: Boolean? = null, onClick: () -> Unit) {
    OutlinedButton(
        onClick = onClick,
        modifier = modifier.heightIn(min = 44.dp)
            .then(if (description != null) Modifier.semantics { contentDescription = description } else Modifier)
            .then(if (selected != null) Modifier.semantics { this.selected = selected } else Modifier),
        shape = ButtonShape,
        contentPadding = PaddingValues(horizontal = 2.dp),
        colors = ButtonDefaults.outlinedButtonColors(
            containerColor = if (selected == true) MaterialTheme.colorScheme.primaryContainer else LocalGlideColors.current.card,
            contentColor = if (selected == true) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface
        ),
        border = androidx.compose.foundation.BorderStroke(1.dp, LocalGlideColors.current.cardBorder)
    ) {
        Text(label, fontFamily = if (mono) MonoFamily else null, fontSize = if (mono) 12.5.sp else 14.sp, maxLines = 1)
    }
}

internal enum class Tone { ACCENT, NEUTRAL, OK, WARN, DANGER }

@Composable
private fun IconTile(icon: ImageVector, tone: Tone = Tone.ACCENT, size: Dp = 36.dp) {
    val glide = LocalGlideColors.current
    val (container, tint) = when (tone) {
        Tone.ACCENT -> MaterialTheme.colorScheme.primaryContainer to MaterialTheme.colorScheme.onPrimaryContainer
        Tone.NEUTRAL -> glide.fill to MaterialTheme.colorScheme.onSurfaceVariant
        Tone.OK -> glide.connectedContainer to glide.connectedDot
        Tone.WARN -> glide.warnContainer to glide.warn
        Tone.DANGER -> glide.alertContainer to glide.onAlert
    }
    Box(Modifier.size(size).background(container, MaterialTheme.shapes.small), contentAlignment = Alignment.Center) {
        Icon(icon, null, Modifier.size(size * 0.56f), tint = tint)
    }
}

/** Card surface: card-bg, hairline, R3. */
@Composable
private fun Card(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier
            .clip(MaterialTheme.shapes.medium)
            .background(LocalGlideColors.current.card)
            .border(1.dp, LocalGlideColors.current.cardBorder, MaterialTheme.shapes.medium),
        content = content
    )
}

private val LocalGrouped = staticCompositionLocalOf { false }

/** One card holding several rows separated by hairlines (m-card + m-lrow). */
@Composable
internal fun Group(content: @Composable ColumnScope.() -> Unit) {
    Card(Modifier.fillMaxWidth()) {
        Column(
            Modifier.fillMaxWidth().background(LocalGlideColors.current.cardBorder),
            verticalArrangement = Arrangement.spacedBy(1.dp)
        ) {
            CompositionLocalProvider(LocalGrouped provides true) { content() }
        }
    }
}

/** Row surface: inside a [Group] it is a plain row, alone it is its own card. */
@Composable
internal fun Modifier.rowSurface(): Modifier {
    val glide = LocalGlideColors.current
    return if (LocalGrouped.current) background(glide.card)
    else clip(MaterialTheme.shapes.medium).background(glide.card).border(1.dp, glide.cardBorder, MaterialTheme.shapes.medium)
}

@Composable
internal fun ListRow(
    icon: ImageVector?,
    title: String,
    subtitle: String? = null,
    tone: Tone = Tone.ACCENT,
    onClick: (() -> Unit)? = null,
    status: Color? = null,
    highlighted: Boolean = false,
    singleLineTitle: Boolean = false,
    monoSubtitle: Boolean = false,
    trailing: @Composable RowScope.() -> Unit = {}
) {
    Row(
        Modifier
            .fillMaxWidth()
            .rowSurface()
            .then(if (highlighted) Modifier.background(MaterialTheme.colorScheme.primaryContainer) else Modifier)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .heightIn(min = 56.dp)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (icon != null) IconTile(icon, tone)
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface,
                maxLines = if (singleLineTitle) 1 else Int.MAX_VALUE, overflow = TextOverflow.Ellipsis)
            if (subtitle != null) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (status != null) {
                        Box(Modifier.size(8.dp).background(status, CircleShape))
                        Spacer(Modifier.width(6.dp))
                    }
                    Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontFamily = if (monoSubtitle) MonoFamily else null,
                        maxLines = if (monoSubtitle) 1 else Int.MAX_VALUE, overflow = TextOverflow.Ellipsis)
                }
            }
        }
        trailing()
    }
}

@Composable
private fun FeatureNavRow(
    icon: ImageVector,
    title: String,
    description: String,
    tone: Tone = Tone.NEUTRAL,
    trailing: ImageVector = Icons.AutoMirrored.Outlined.KeyboardArrowRight,
    onClick: () -> Unit
) {
    ListRow(icon, title, description, tone, onClick) {
        Icon(trailing, null, tint = LocalGlideColors.current.fgMuted)
    }
}

@Composable
private fun FeatureToggleRow(
    icon: ImageVector,
    title: String,
    description: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    ListRow(icon, title, description, if (checked) Tone.ACCENT else Tone.NEUTRAL) {
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = Modifier.semantics { contentDescription = title }
        )
    }
}

@Composable
private fun FeatureToggleList(selectedFeatures: Set<String>, onFeatureChange: (String, Boolean) -> Unit) {
    Group {
        features.forEach { feature ->
            FeatureToggleRow(
                icon = feature.icon,
                title = feature.title,
                description = feature.description,
                checked = feature.id in selectedFeatures,
                onCheckedChange = { onFeatureChange(feature.id, it) }
            )
        }
    }
}

/** Quick action tile: icon chip over a label. */
@Composable
private fun QuickTile(icon: ImageVector, label: String, modifier: Modifier = Modifier, sub: String? = null, big: Boolean = false,
                      enabled: Boolean = true, onClick: () -> Unit) {
    val glide = LocalGlideColors.current
    Column(
        modifier
            .heightIn(min = if (big) 104.dp else 76.dp)
            .alpha(if (enabled) 1f else 0.45f)
            .clip(MaterialTheme.shapes.medium)
            .background(glide.card)
            .border(1.dp, glide.cardBorder, MaterialTheme.shapes.medium)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(if (big) 16.dp else 12.dp),
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        IconTile(icon, Tone.ACCENT, if (big) 40.dp else 32.dp)
        Spacer(Modifier.height(8.dp))
        Column {
            Text(label, fontSize = if (big) 15.sp else 13.5.sp, lineHeight = if (big) 21.sp else 18.sp, fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurface, maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (sub != null) Caption(sub)
        }
    }
}

@Composable
internal fun TileGrid(columns: Int, tiles: List<Triple<ImageVector, String, () -> Unit>>, enabled: Boolean = true) {
    tiles.chunked(columns).forEachIndexed { i, row ->
        if (i > 0) Spacer(Modifier.height(8.dp))
        Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            row.forEach { (icon, label, onClick) -> QuickTile(icon, label, Modifier.weight(1f).fillMaxHeight(), enabled = enabled, onClick = onClick) }
            repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
        }
    }
}

/** Banner (m-banner): accent-soft for information, warn-soft for problems. */
@Composable
internal fun InfoCard(icon: ImageVector, title: String, description: String, warn: Boolean = false) {
    val glide = LocalGlideColors.current
    Row(
        Modifier.fillMaxWidth()
            .background(if (warn) glide.warnContainer else MaterialTheme.colorScheme.primaryContainer, MaterialTheme.shapes.medium)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, null, Modifier.size(20.dp), tint = if (warn) glide.warn else MaterialTheme.colorScheme.primary)
        Spacer(Modifier.width(12.dp))
        Column {
            Text(title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
            Text(description, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun TipCard(title: String, description: String) = InfoCard(Icons.Outlined.Lightbulb, title, description)

/** Concentric "searching" rings around a laptop (setup step 2). */
@Composable
private fun Radar(modifier: Modifier = Modifier) {
    Box(modifier, contentAlignment = Alignment.Center) {
        Box(Modifier.size(160.dp).border(1.dp, MaterialTheme.colorScheme.outline, CircleShape), contentAlignment = Alignment.Center) {
            Box(Modifier.size(112.dp).border(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.32f), CircleShape), contentAlignment = Alignment.Center) {
                Box(Modifier.size(64.dp).background(MaterialTheme.colorScheme.primaryContainer, CircleShape), contentAlignment = Alignment.Center) {
                    Icon(Icons.Outlined.Laptop, null, tint = MaterialTheme.colorScheme.onPrimaryContainer)
                }
            }
        }
    }
}

/** Laptop window and phone, drawn from Meridian surfaces (setup welcome). */
@Composable
private fun DeviceIllustration() {
    val glide = LocalGlideColors.current
    val scheme = MaterialTheme.colorScheme
    Box(Modifier.size(300.dp, 260.dp)) {
        Column(
            Modifier.offset(0.dp, 36.dp).size(236.dp, 150.dp)
                .background(glide.card, MaterialTheme.shapes.medium)
                .border(1.dp, scheme.outline, MaterialTheme.shapes.medium)
                .padding(10.dp)
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                repeat(3) { Box(Modifier.size(7.dp).background(glide.fill.copy(alpha = 0.14f), CircleShape)) }
            }
            Spacer(Modifier.height(8.dp))
            Row(Modifier.fillMaxSize().background(scheme.background, MaterialTheme.shapes.small).padding(8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(Modifier.width(64.dp).fillMaxHeight().background(scheme.surfaceVariant, RoundedCornerShape(6.dp)))
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Box(Modifier.fillMaxWidth(0.7f).height(8.dp).background(glide.fill.copy(alpha = 0.09f), RoundedCornerShape(4.dp)))
                    Box(Modifier.fillMaxWidth(0.5f).height(8.dp).background(glide.fill.copy(alpha = 0.09f), RoundedCornerShape(4.dp)))
                    Box(Modifier.fillMaxWidth().height(28.dp).background(scheme.primaryContainer, RoundedCornerShape(6.dp)))
                }
            }
        }
        Box(Modifier.offset(36.dp, 186.dp).size(164.dp, 10.dp).background(glide.fill.copy(alpha = 0.14f), RoundedCornerShape(bottomStart = 6.dp, bottomEnd = 6.dp)))
        Box(
            Modifier.align(Alignment.TopEnd).offset(0.dp, 70.dp).size(96.dp, 184.dp)
                .background(scheme.inverseSurface, RoundedCornerShape(18.dp)).padding(6.dp)
        ) {
            Column(
                Modifier.fillMaxSize().background(scheme.background, RoundedCornerShape(13.dp)).padding(horizontal = 8.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Box(Modifier.fillMaxWidth().height(22.dp).background(glide.card, RoundedCornerShape(6.dp)).border(1.dp, glide.cardBorder, RoundedCornerShape(6.dp)))
                repeat(2) { r ->
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        repeat(2) { c ->
                            Box(Modifier.weight(1f).height(26.dp).background(if (r == 1 && c == 1) scheme.primary else scheme.primaryContainer, RoundedCornerShape(5.dp)))
                        }
                    }
                }
            }
        }
        Icon(Icons.Outlined.WifiTethering, null, Modifier.offset(196.dp, 20.dp), tint = scheme.primary)
    }
}

/** Observable (Compose-state backed) view of "is any device connected". */
private val PairingConnector.online: Boolean
    get() = GlideHub.connectedDevices.isNotEmpty()
