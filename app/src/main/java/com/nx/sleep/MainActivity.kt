package com.nx.sleep

import android.Manifest
import android.annotation.SuppressLint
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Insights
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.health.connect.client.PermissionController
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.nx.sleep.alarm.SmartAlarm
import com.nx.sleep.health.HealthConnect
import com.nx.sleep.ui.AppViewModel
import com.nx.sleep.ui.screens.AnalysisScreen
import com.nx.sleep.ui.screens.HistoryScreen
import com.nx.sleep.ui.screens.HomeScreen
import com.nx.sleep.ui.screens.LibraryActions
import com.nx.sleep.ui.screens.LibraryScreen
import com.nx.sleep.ui.screens.OnboardingScreen
import com.nx.sleep.ui.screens.PermissionStatus
import com.nx.sleep.ui.screens.RecordingScreen
import com.nx.sleep.ui.screens.SettingsActions
import com.nx.sleep.ui.screens.SettingsScreen
import com.nx.sleep.ui.components.NxBackground
import com.nx.sleep.ui.theme.Nx
import com.nx.sleep.ui.theme.NxTheme

object Routes { const val HOME = "home"; const val ANALYSIS = "analysis"; const val LIBRARY = "library"; const val HISTORY = "history"; const val SETTINGS = "settings"; const val RECORDING = "recording"; const val ONBOARDING = "onboarding" }

class MainActivity : ComponentActivity() {
    private val vm: AppViewModel by viewModels()
    private val openRecording = mutableIntStateOf(0)

    override fun onCreate(savedInstanceState: Bundle?) {
        val splash = installSplashScreen()
        super.onCreate(savedInstanceState)
        splash.setKeepOnScreenCondition { !vm.settingsLoaded.value }
        enableEdgeToEdge()
        if (intent?.getBooleanExtra(EXTRA_OPEN_RECORDING, false) == true) openRecording.intValue++
        setContent { NxTheme { NxBackground { App(vm, openRecording.intValue) } } }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (intent.getBooleanExtra(EXTRA_OPEN_RECORDING, false)) openRecording.intValue++
    }

    companion object { const val EXTRA_OPEN_RECORDING = "open_recording" }
}

@SuppressLint("BatteryLife")
@Composable
fun App(vm: AppViewModel, openRecordingSignal: Int) {
    val ctx = LocalContext.current
    val nav = rememberNavController()
    val settings by vm.settings.collectAsState()
    val loaded by vm.settingsLoaded.collectAsState()
    val reports by vm.reports.collectAsState()
    val live by vm.live.collectAsState()
    val clips by vm.clips.collectAsState()
    val selected by vm.selectedNight.collectAsState()
    val player by vm.playerState.collectAsState()
    val calibration by vm.calibration.collectAsState()
    val recovered by vm.recovered.collectAsState()
    val message by vm.message.collectAsState()
    val snackbar = remember { SnackbarHostState() }
    var permTick by remember { mutableIntStateOf(0) }
    var pendingStart by remember { mutableStateOf(false) }

    // Rafraîchit l'état des autorisations à chaque retour au premier plan
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(lifecycle) { lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) { permTick++ } }
    val perms by produceState(PermissionStatus(), permTick) { value = permissionStatus(ctx) }

    LaunchedEffect(message) { message?.let { snackbar.showSnackbar(it); vm.message.value = null } }
    LaunchedEffect(openRecordingSignal) { if (openRecordingSignal > 0) nav.navigate(Routes.RECORDING) { launchSingleTop = true } }

    fun startNight() {
        vm.startNight(); nav.navigate(Routes.RECORDING) { launchSingleTop = true }
    }
    val micLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        permTick++
        if (ok && pendingStart) startNight() else if (!ok) vm.toast("Le microphone est nécessaire pour analyser la nuit")
        pendingStart = false
    }
    val notifLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { permTick++ }
    val hcLauncher = rememberLauncherForActivityResult(PermissionController.createRequestPermissionResultContract()) { granted ->
        permTick++
        val ok = granted.containsAll(HealthConnect.permissions)
        vm.updateSettings { it.copy(healthConnect = ok) }
        vm.toast(if (ok) "Health Connect connecté" else "Autorisation Health Connect refusée")
    }
    val backupLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri -> uri?.let { vm.backup(it, backupAudio) } }
    val restoreLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let { vm.restore(it) { restartApp(ctx) } }
    }

    fun requestStart() {
        if (ContextCompat.checkSelfPermission(ctx, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            pendingStart = true; micLauncher.launch(Manifest.permission.RECORD_AUDIO); return
        }
        if (Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED)
            notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        startNight()
    }
    val requestNotif = { if (Build.VERSION.SDK_INT >= 33) notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS) else openAppSettings(ctx) }
    val requestBattery = {
        runCatching { ctx.startActivity(Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:" + ctx.packageName))) }
            .onFailure { openAppSettings(ctx) }; Unit
    }

    if (!loaded) return
    val start = if (settings.onboardingDone) Routes.HOME else Routes.ONBOARDING
    val backStack by nav.currentBackStackEntryAsState()
    val route = backStack?.destination?.route

    Box(Modifier.fillMaxSize()) {
        NavHost(nav, start, Modifier.fillMaxSize()) {
            composable(Routes.ONBOARDING) {
                OnboardingScreen(perms, { micLauncher.launch(Manifest.permission.RECORD_AUDIO) }, requestNotif, requestBattery) {
                    vm.updateSettings { it.copy(onboardingDone = true) }
                    nav.navigate(Routes.HOME) { popUpTo(Routes.ONBOARDING) { inclusive = true } }
                }
            }
            composable(Routes.HOME) {
                HomeScreen(reports, live, settings, recovered, ::requestStart, { nav.navigate(Routes.RECORDING) },
                    { id -> vm.selectedNight.value = id; nav.navigateTab(Routes.ANALYSIS) }, { nav.navigateTab(Routes.SETTINGS) })
            }
            composable(Routes.RECORDING) {
                LaunchedEffect(live.running, live.starting) {
                    if (!live.running && !live.starting) { nav.popBackStack(Routes.HOME, false) ; if (live.nightId != null) nav.navigateTab(Routes.ANALYSIS) }
                }
                RecordingScreen(live, settings.dimScreenDuringNight, onStop = { vm.stopNight() }, onBack = { nav.popBackStack() })
            }
            composable(Routes.ANALYSIS) {
                val id = selected ?: reports?.firstOrNull()?.night?.id
                val events by produceState(emptyList<com.nx.sleep.data.EventEntity>(), id, clips) { value = id?.let { vm.eventsFor(it) } ?: emptyList() }
                AnalysisScreen(reports, id, events, player, { vm.selectedNight.value = it }, vm::play,
                    onPlayFull = { t -> reports?.firstOrNull { it.night.id == id }?.night?.let { vm.playFullNight(it, t) } })
            }
            composable(Routes.LIBRARY) {
                LibraryScreen(clips, player, LibraryActions(vm::play, vm::seek, vm::skip, vm::stopPlayback, { e, f -> vm.setFavorite(e, f) },
                    { e, c -> vm.relabel(e, c) }, vm::shareClip, vm::deleteEvent))
            }
            composable(Routes.HISTORY) {
                HistoryScreen(reports, { id -> vm.selectedNight.value = id; nav.navigateTab(Routes.ANALYSIS) }, vm::exportPdf, { vm.exportCsv(it, false) })
            }
            composable(Routes.SETTINGS) {
                val storage by produceState(0L to 0L, clips, permTick) { value = vm.storage() }
                SettingsScreen(settings, perms, storage, calibration, live.running, SettingsActions(
                    update = { f -> vm.updateSettings(f) },
                    calibrate = {
                        if (ContextCompat.checkSelfPermission(ctx, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) vm.calibrate()
                        else micLauncher.launch(Manifest.permission.RECORD_AUDIO)
                    },
                    requestMic = { micLauncher.launch(Manifest.permission.RECORD_AUDIO) },
                    requestNotifications = requestNotif,
                    requestExactAlarm = { if (Build.VERSION.SDK_INT >= 31) runCatching { ctx.startActivity(Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:" + ctx.packageName))) } },
                    requestBattery = requestBattery,
                    connectHealth = {
                        if (HealthConnect.available(ctx)) hcLauncher.launch(HealthConnect.permissions)
                        else vm.toast("Health Connect n'est pas disponible sur cet appareil")
                    },
                    backup = { audio -> backupAudio = audio; backupLauncher.launch("nx-sleep-sauvegarde-${com.nx.sleep.ui.Fmt.isoDate(System.currentTimeMillis())}.zip") },
                    restore = { restoreLauncher.launch(arrayOf("application/zip", "application/octet-stream")) },
                    purge = { vm.purgeAudio(settings.retentionDays.coerceAtLeast(1)) },
                    deleteAll = { vm.deleteAll() },
                ))
            }
        }
        val tabs = listOf(
            Triple(Routes.HOME, "Accueil", Icons.Rounded.Home), Triple(Routes.ANALYSIS, "Analyse", Icons.Rounded.Insights),
            Triple(Routes.LIBRARY, "Sons", Icons.Rounded.LibraryMusic), Triple(Routes.HISTORY, "Historique", Icons.Rounded.CalendarMonth),
            Triple(Routes.SETTINGS, "Réglages", Icons.Rounded.Settings),
        )
        AnimatedVisibility(route in tabs.map { it.first }, Modifier.align(Alignment.BottomCenter), enter = slideInVertically { it } + fadeIn(), exit = slideOutVertically { it } + fadeOut()) {
            BottomBar(tabs, route) { nav.navigateTab(it) }
        }
        SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 96.dp)) {
            Snackbar(it, containerColor = Nx.SurfaceHigh, contentColor = Nx.Text)
        }
    }
}

private var backupAudio = true

private fun NavHostController.navigateTab(route: String) = navigate(route) {
    popUpTo(Routes.HOME) { saveState = true }; launchSingleTop = true; restoreState = route != Routes.ANALYSIS
}

@Composable
private fun BottomBar(tabs: List<Triple<String, String, ImageVector>>, route: String?, onSelect: (String) -> Unit) {
    val shape = RoundedCornerShape(30.dp)
    Row(
        Modifier.navigationBarsPadding().padding(horizontal = 14.dp, vertical = 10.dp).fillMaxWidth().height(70.dp).clip(shape)
            .background(Brush.verticalGradient(listOf(Color(0xF0182050), Color(0xF20D1336))))
            .border(1.dp, Brush.linearGradient(listOf(Color(0x40C4B5FD), Color(0x1A7DD3FC))), shape)
            .testTag("bottom_bar"),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        for ((r, label, icon) in tabs) {
            val sel = r == route
            Column(
                Modifier.weight(1f).fillMaxSize().clickable { onSelect(r) }.testTag("tab_$r"),
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = androidx.compose.foundation.layout.Arrangement.Center,
            ) {
                Box(Modifier.size(44.dp, 30.dp).clip(RoundedCornerShape(15.dp)).background(if (sel) Nx.brandGradient else Brush.linearGradient(listOf(Color.Transparent, Color.Transparent))),
                    contentAlignment = Alignment.Center) {
                    Icon(icon, label, tint = if (sel) Color.White else Nx.TextMuted, modifier = Modifier.size(21.dp))
                }
                Text(label, style = MaterialTheme.typography.labelSmall, color = if (sel) Nx.Text else Nx.TextMuted, maxLines = 1)
            }
        }
    }
}

private suspend fun permissionStatus(ctx: android.content.Context): PermissionStatus {
    fun has(p: String) = ContextCompat.checkSelfPermission(ctx, p) == PackageManager.PERMISSION_GRANTED
    val pm = ctx.getSystemService(PowerManager::class.java)
    val hcAvail = runCatching { HealthConnect.available(ctx) }.getOrDefault(false)
    return PermissionStatus(
        mic = has(Manifest.permission.RECORD_AUDIO),
        notifications = Build.VERSION.SDK_INT < 33 || has(Manifest.permission.POST_NOTIFICATIONS),
        exactAlarm = SmartAlarm.canExact(ctx),
        batteryUnrestricted = pm.isIgnoringBatteryOptimizations(ctx.packageName),
        healthAvailable = hcAvail,
        healthGranted = hcAvail && HealthConnect.hasPermission(ctx),
    )
}

private fun openAppSettings(ctx: android.content.Context) {
    ctx.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + ctx.packageName)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
}

private fun restartApp(ctx: android.content.Context) {
    val i = ctx.packageManager.getLaunchIntentForPackage(ctx.packageName)!!.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
    ctx.startActivity(i)
    Runtime.getRuntime().exit(0)
}

