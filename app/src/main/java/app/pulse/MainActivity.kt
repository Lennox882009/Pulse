package app.pulse

import android.Manifest
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.compose.animation.togetherWith
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Face
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import kotlinx.coroutines.flow.drop
import androidx.compose.runtime.MutableIntState
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.health.connect.client.PermissionController
import app.pulse.ui.C
import app.pulse.ui.AuroraBackground
import app.pulse.ui.GlassIconButton
import app.pulse.ui.GlassNavBar
import app.pulse.ui.CoachScreen
import app.pulse.ui.NutritionScreen
import app.pulse.ui.GoalSetupScreen
import app.pulse.ui.OnboardingScreen
import app.pulse.ui.PulseTheme
import app.pulse.ui.SettingsScreen
import app.pulse.ui.SettingsPages
import app.pulse.ui.SleepScreen
import app.pulse.ui.MetricDetailScreen
import app.pulse.ui.TodayScreen
import app.pulse.ui.swipeHorizontal
import app.pulse.ui.TrendMetric
import app.pulse.ui.WorkoutsScreen

class MainActivity : ComponentActivity() {
    companion object {
        /** La notifica del riepilogo settimanale apre direttamente la pagina Insight. */
        const val EXTRA_OPEN_INSIGHTS = "open_insights"

        /** Le notifiche di Salute aprono la sezione Malanni. */
        const val EXTRA_OPEN_HEALTH = "open_health"

        /** Le notifiche di recupero aprono la sezione Recupero. */
        const val EXTRA_OPEN_RECOVERY = "open_recovery"

        /** I widget aprono Pulse già nella conversazione vocale (Live) o con la fotocamera per un piatto. */
        const val EXTRA_START_LIVE = "start_live"
        const val EXTRA_DISH_PHOTO = "dish_photo"
        const val EXTRA_OPEN_FEEDBACK = "open_feedback"
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (intent.getBooleanExtra(EXTRA_OPEN_INSIGHTS, false)) vm.openInsights = true
        if (intent.getBooleanExtra(EXTRA_OPEN_HEALTH, false)) vm.healthRequest = 1
        if (intent.getBooleanExtra(EXTRA_OPEN_RECOVERY, false)) vm.healthRequest = 2
        if (intent.getBooleanExtra(EXTRA_START_LIVE, false)) vm.widgetLiveRequest = true
        if (intent.getBooleanExtra(EXTRA_DISH_PHOTO, false)) vm.widgetDishRequest = true
        if (intent.getBooleanExtra(EXTRA_OPEN_FEEDBACK, false)) vm.showFeedback = true
    }

    private val vm: MainViewModel by viewModels()

    override fun onStart() {
        super.onStart()
        vm.syncHevy() // niente se Hevy non è collegato o è stato aggiornato da poco
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (savedInstanceState == null && intent?.getBooleanExtra(EXTRA_OPEN_INSIGHTS, false) == true) vm.openInsights = true
        if (savedInstanceState == null && intent?.getBooleanExtra(EXTRA_OPEN_HEALTH, false) == true) vm.healthRequest = 1
        if (savedInstanceState == null && intent?.getBooleanExtra(EXTRA_OPEN_RECOVERY, false) == true) vm.healthRequest = 2
        if (savedInstanceState == null && intent?.getBooleanExtra(EXTRA_START_LIVE, false) == true) vm.widgetLiveRequest = true
        if (savedInstanceState == null && intent?.getBooleanExtra(EXTRA_DISH_PHOTO, false) == true) vm.widgetDishRequest = true
        if (savedInstanceState == null && intent?.getBooleanExtra(EXTRA_OPEN_FEEDBACK, false) == true) vm.showFeedback = true
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
        )
        setContent {
            // Lo stato di navigazione vive fuori dal tema: cambiare colore non riporta a "Oggi".
            val tabState = rememberSaveable { mutableIntStateOf(0) }
            val settingsState = rememberSaveable { mutableStateOf(false) }
            val detailState = rememberSaveable { mutableStateOf<String?>(null) }
            val settingsPageState = rememberSaveable { mutableStateOf<String?>(null) }
            PulseTheme(vm.themeMode, vm.amoled, vm.accentKey) {
                if (vm.onboardingDone && vm.setupDone) {
                    Box(Modifier.fillMaxSize()) {
                        androidx.compose.runtime.LaunchedEffect(vm.error) {
                            // Un messaggio di errore resta qualche secondo e poi se ne va da solo.
                            if (vm.error != null) { kotlinx.coroutines.delay(7000); vm.dismissError() }
                        }
                        androidx.compose.runtime.CompositionLocalProvider(
                            app.pulse.ui.LocalErrorText provides vm.error,
                            app.pulse.ui.LocalErrorDismiss provides { vm.dismissError() },
                        ) {
                            PulseApp(vm, tabState, settingsState, detailState, settingsPageState)
                        }
                        app.pulse.ui.VoiceOverlay(vm)
                    }
                } else {
                    Box(Modifier.fillMaxSize()) {
                        AuroraBackground()
                        if (vm.onboardingDone) GoalSetupScreen(vm) else OnboardingScreen(vm)
                    }
                }
            }
        }
    }

    override fun onStop() {
        super.onStop()
        if (!isChangingConfigurations) vm.onAppStopped()
    }

    override fun onResume() {
        super.onResume()
        vm.ensureBackgroundSync()
        vm.refresh()
    }
}

private data class Tab(val title: String, val icon: ImageVector)

private val tabs = listOf(
    Tab("Oggi", Icons.Filled.Home),
    Tab("Salute", Icons.Filled.Star),
    Tab("Sport", Icons.Filled.PlayArrow),
    Tab("Cibo", Icons.Filled.ShoppingCart),
    Tab("Coach", Icons.Filled.Face),
)

@Composable
fun PulseApp(
    vm: MainViewModel,
    tabState: MutableIntState,
    settingsState: MutableState<Boolean>,
    detailState: MutableState<String?>,
    settingsPageState: MutableState<String?>,
) {
    var tab by tabState
    // Le cinque schermate sono pagine di un pager: lo swipe le cambia e l'indicatore della barra segue il dito.
    val pagerState = androidx.compose.foundation.pager.rememberPagerState(initialPage = tab.coerceIn(0, tabs.size - 1)) { tabs.size }
    androidx.compose.runtime.LaunchedEffect(tab) {
        val target = tab.coerceIn(0, tabs.size - 1)
        if (pagerState.currentPage == target && pagerState.targetPage == target) return@LaunchedEffect
        // Scorrimento continuo da dove si è fino alla pagina scelta. animateScrollToPage da più di tre pagine di distanza
        // salta prima a una pagina vicina (Cibo, per Coach) e poi scorre l'ultimo tratto: lo scatto che si vedeva.
        val pages = (target - pagerState.currentPage) - pagerState.currentPageOffsetFraction
        val distance = pages * (pagerState.layoutInfo.pageSize + pagerState.layoutInfo.pageSpacing)
        val millis = 220 + 70 * kotlin.math.ceil(kotlin.math.abs(pages)).toInt()
        pagerState.animateScrollBy(distance, androidx.compose.animation.core.tween(millis, easing = androidx.compose.animation.core.FastOutSlowInEasing))
    }
    val tick = app.pulse.ui.rememberTick()
    androidx.compose.runtime.LaunchedEffect(pagerState) {
        androidx.compose.runtime.snapshotFlow { pagerState.settledPage }.drop(1).collect { if (it != tabState.intValue) { tick(); tabState.intValue = it } }
    }
    var showSettings by settingsState
    var detailName by detailState
    var showCalendar by rememberSaveable { mutableStateOf(false) }
    androidx.compose.runtime.LaunchedEffect(vm.healthRequest) { if (vm.healthRequest != null) { showSettings = false; settingsPageState.value = null; detailName = null; showCalendar = false; tab = 1 } }
    androidx.compose.runtime.LaunchedEffect(vm.settingsRequest) { vm.settingsRequest?.let { settingsPageState.value = it; showSettings = true; vm.settingsRequest = null } }
    androidx.compose.runtime.LaunchedEffect(vm.calendarRequest) { if (vm.calendarRequest != null) { showSettings = false; settingsPageState.value = null; detailName = null; showCalendar = true } }
    // Lo storico del sonno si apre sopra Salute, scheda Sonno.
    androidx.compose.runtime.LaunchedEffect(vm.sleepHistoryRequest) { if (vm.sleepHistoryRequest != null) { showSettings = false; settingsPageState.value = null; detailName = null; showCalendar = false; vm.healthSection = 0; tab = 1 } }
    // Lo Storico si apre sopra la pagina Sport, che lo mostra quando trova la richiesta.
    androidx.compose.runtime.LaunchedEffect(vm.historyRequest) { if (vm.historyRequest != null) { showSettings = false; settingsPageState.value = null; detailName = null; showCalendar = false; tab = 2 } }
    BackHandler(enabled = showCalendar && !showSettings) { showCalendar = false }
    val backupCreate = rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.CreateDocument("application/zip")) { uri -> uri?.let { vm.exportBackup(it) } }
    val backupOpen = rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.OpenDocument()) { uri -> uri?.let { vm.pendingRestore = it } }
    androidx.compose.runtime.LaunchedEffect(vm.backupRequest) {
        if (vm.backupRequest) { vm.backupRequest = false; backupCreate.launch("pulse-backup-${java.time.LocalDate.now()}.zip") }
    }
    androidx.compose.runtime.LaunchedEffect(vm.restoreRequest) {
        if (vm.restoreRequest) { vm.restoreRequest = false; backupOpen.launch(arrayOf("application/zip", "application/octet-stream")) }
    }
    val reportContext = androidx.compose.ui.platform.LocalContext.current
    // Tasti dei widget: Live apre la voce, Foto apre la fotocamera. Il pasto passa sempre dalla card da confermare.
    val widgetMic = rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.RequestPermission()) { granted -> if (granted) vm.startVoice() }
    androidx.compose.runtime.LaunchedEffect(vm.widgetLiveRequest) {
        if (!vm.widgetLiveRequest) return@LaunchedEffect
        vm.widgetLiveRequest = false
        showSettings = false; settingsPageState.value = null; detailName = null; showCalendar = false
        if (androidx.core.content.ContextCompat.checkSelfPermission(reportContext, android.Manifest.permission.RECORD_AUDIO) == android.content.pm.PackageManager.PERMISSION_GRANTED) vm.startVoice()
        else widgetMic.launch(android.Manifest.permission.RECORD_AUDIO)
    }
    var dishUri by androidx.compose.runtime.remember { mutableStateOf<android.net.Uri?>(null) }
    val dishCamera = rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.TakePicture()) { ok ->
        if (ok) dishUri?.let { vm.sendDishPhoto(it) }
    }
    fun launchDishCamera() {
        val dir = java.io.File(reportContext.cacheDir, "camera").also { it.mkdirs() }
        val uri = androidx.core.content.FileProvider.getUriForFile(reportContext, reportContext.packageName + ".fileprovider", java.io.File.createTempFile("foto", ".jpg", dir))
        dishUri = uri
        dishCamera.launch(uri)
    }
    val dishPermission = rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.RequestPermission()) { granted -> if (granted) launchDishCamera() }
    androidx.compose.runtime.LaunchedEffect(vm.widgetDishRequest) {
        if (!vm.widgetDishRequest) return@LaunchedEffect
        vm.widgetDishRequest = false
        showSettings = false; settingsPageState.value = null; detailName = null; showCalendar = false
        tab = 4
        if (androidx.core.content.ContextCompat.checkSelfPermission(reportContext, android.Manifest.permission.CAMERA) == android.content.pm.PackageManager.PERMISSION_GRANTED) launchDishCamera()
        else dishPermission.launch(android.Manifest.permission.CAMERA)
    }
    androidx.compose.runtime.LaunchedEffect(vm.shareFile) {
        vm.shareFile?.let { uri ->
            vm.shareFile = null
            val send = Intent(Intent.ACTION_SEND).setType("application/pdf").putExtra(Intent.EXTRA_STREAM, uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            reportContext.startActivity(Intent.createChooser(send, "Condividi il report"))
        }
    }
    vm.pendingRestore?.let { uri ->
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { vm.pendingRestore = null },
            title = { androidx.compose.material3.Text("Ripristinare questo backup?") },
            text = { androidx.compose.material3.Text("Tutti i dati attuali di Pulse (cibo, storico, allenamenti, chat, impostazioni) vengono sostituiti da quelli del file. Le chiavi API restano quelle che hai ora. Non si può annullare.") },
            confirmButton = { androidx.compose.material3.TextButton(onClick = { vm.pendingRestore = null; vm.restoreBackup(uri) }) { androidx.compose.material3.Text("Ripristina") } },
            dismissButton = { androidx.compose.material3.TextButton(onClick = { vm.pendingRestore = null }) { androidx.compose.material3.Text("Annulla") } },
        )
    }
    if (vm.adaptiveNotice) {
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { vm.dismissAdaptiveNotice() },
            title = { androidx.compose.material3.Text("Obiettivo giornaliero") },
            text = { androidx.compose.material3.Text("Per evitare sottostime dal bracciale, il tuo obiettivo giornaliero ora include già la media dei tuoi allenamenti. Puoi cambiarlo in Impostazioni, Obiettivi.") },
            confirmButton = { androidx.compose.material3.TextButton(onClick = { vm.dismissAdaptiveNotice() }) { androidx.compose.material3.Text("Ho capito") } },
        )
    }
    app.pulse.ui.RecoveryTimerScreen(vm)
    app.pulse.ui.FeedbackScreen(vm)
    androidx.compose.runtime.LaunchedEffect(vm.openCoachTab) { if (vm.openCoachTab) { showSettings = false; settingsPageState.value = null; detailName = null; showCalendar = false; tab = tabs.lastIndex; vm.openCoachTab = false } }
    androidx.compose.runtime.LaunchedEffect(vm.goToChatHistory) { if (vm.goToChatHistory) { showSettings = false; settingsPageState.value = null; tab = tabs.lastIndex } }
    val detail = detailName?.let { n -> TrendMetric.entries.firstOrNull { it.name == n } }

    val launcher = rememberLauncherForActivityResult(
        PermissionController.createRequestPermissionResultContract(),
    ) { vm.refresh() }
    val requestPermissions: () -> Unit = { launcher.launch(vm.permissions) }
    val requestWritePermissions: () -> Unit = { launcher.launch(vm.writePermissions) }
    val backgroundPermissionLauncher = rememberLauncherForActivityResult(
        PermissionController.createRequestPermissionResultContract(),
    ) { granted ->
        if (androidx.health.connect.client.permission.HealthPermission.PERMISSION_READ_HEALTH_DATA_IN_BACKGROUND in granted) {
            vm.ensureBackgroundSync()
        }
        vm.refresh()
    }
    val historyPermissionLauncher = rememberLauncherForActivityResult(
        PermissionController.createRequestPermissionResultContract(),
    ) { granted ->
        if (androidx.health.connect.client.permission.HealthPermission.PERMISSION_READ_HEALTH_DATA_HISTORY in granted) {
            vm.onHistoryPermissionGranted()
        }
    }
    val calendarPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) { vm.refresh() }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { vm.setNotifications() }
    val notifContext = androidx.compose.ui.platform.LocalContext.current
    val askNotifications = {
        if (android.os.Build.VERSION.SDK_INT >= 33 && !app.pulse.notif.Notifier.canNotify(notifContext)) {
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }
    androidx.compose.runtime.LaunchedEffect(Unit) {
        if (!vm.prefs.notifPermissionAsked) {
            vm.prefs.notifPermissionAsked = true
            askNotifications()
        }
    }

    var settingsPage by settingsPageState
    BackHandler(enabled = showSettings) { if (settingsPage != null) settingsPage = SettingsPages.parent(settingsPage) else showSettings = false }
    BackHandler(enabled = detail != null && !showSettings) { detailName = null }

    Box(Modifier.fillMaxSize()) {
    TopicBackground(vm, pagerState, plain = showSettings || showCalendar || detail != null)
    // La barra in basso resta sempre al suo posto: la tastiera la copre mentre sale e la scopre mentre scende,
    // senza che compaia o sparisca a scatti. Il contenuto si accorcia fino al bordo della tastiera.
    val density = androidx.compose.ui.platform.LocalDensity.current
    val imeDp = with(density) { WindowInsets.ime.getBottom(density).toDp() }
    Scaffold(
        containerColor = Color.Transparent,
        topBar = {
            Row(
                Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(start = 20.dp, end = 16.dp, top = 8.dp, bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (showSettings && settingsPage != null) {
                    GlassIconButton(Icons.AutoMirrored.Filled.ArrowBack, "Indietro") { settingsPage = SettingsPages.parent(settingsPage) }
                } else if (!showSettings && showCalendar) {
                    GlassIconButton(Icons.AutoMirrored.Filled.ArrowBack, "Indietro") { showCalendar = false }
                } else if (!showSettings) {
                    GlassIconButton(Icons.Filled.DateRange, "Calendario allenamenti") { showCalendar = true }
                }
                Text(
                    if (showSettings) SettingsPages.title(settingsPage) else if (showCalendar) "Calendario" else tabs[tab].title,
                    color = C.text,
                    fontSize = 32.sp,
                    // Senza, i titoli su due righe si sovrappongono: l'interlinea ereditata è più bassa del carattere.
                    lineHeight = 38.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f),
                )
                if (!showSettings && !showCalendar) {
                    GlassIconButton(Icons.Filled.Refresh, "Aggiorna") { vm.refresh(force = true) }
                    GlassIconButton(Icons.Filled.Settings, "Impostazioni") { settingsPage = SettingsPages.forTab(tabs[tab].title); showSettings = true }
                }
            }
        },
        bottomBar = {
            GlassNavBar(
                titles = tabs.map { it.title },
                icons = tabs.map { it.icon },
                selected = if (showSettings) -1 else tab,
                position = { pagerState.currentPage + pagerState.currentPageOffsetFraction },
                onSelect = {
                    tab = it
                    showCalendar = false
                    showSettings = false
                    settingsPage = null
                    detailName = null
                },
            )
        },
    ) { pad ->
        Box(Modifier.padding(pad).padding(bottom = (imeDp - pad.calculateBottomPadding()).coerceAtLeast(0.dp))) {
            val err = vm.error
            androidx.compose.animation.AnimatedContent(
                targetState = showSettings,
                transitionSpec = {
                    if (targetState) {
                        (androidx.compose.animation.slideInVertically(softSpring()) { it / 10 } + androidx.compose.animation.fadeIn(softSpring()))
                            .togetherWith(androidx.compose.animation.fadeOut(softSpring()))
                    } else {
                        androidx.compose.animation.fadeIn(softSpring())
                            .togetherWith(androidx.compose.animation.slideOutVertically(softSpring()) { it / 10 } + androidx.compose.animation.fadeOut(softSpring()))
                    }
                },
                label = "settings",
            ) { settingsOpen ->
            if (settingsOpen) {
                SettingsScreen(
                    vm = vm,
                    page = settingsPage,
                    onOpen = { settingsPage = it },
                    onDone = { showSettings = false; settingsPage = null },
                    onRequestCalendarPermission = {
                        calendarPermissionLauncher.launch(arrayOf(Manifest.permission.READ_CALENDAR, Manifest.permission.WRITE_CALENDAR))
                    },
                    onRequestNotificationPermission = { askNotifications() },
                    onRequestHealthPermissions = requestPermissions,
                    onRequestWritePermissions = requestWritePermissions,
                    onRequestHistoryPermission = {
                        if (vm.historyReadFeatureAvailable()) {
                            historyPermissionLauncher.launch(
                                setOf(androidx.health.connect.client.permission.HealthPermission.PERMISSION_READ_HEALTH_DATA_HISTORY),
                            )
                        }
                    },
                    onRequestBackgroundPermission = {
                        if (vm.backgroundReadFeatureAvailable()) {
                            backgroundPermissionLauncher.launch(
                                setOf(androidx.health.connect.client.permission.HealthPermission.PERMISSION_READ_HEALTH_DATA_IN_BACKGROUND),
                            )
                        }
                    },
                )
            } else {
                androidx.compose.animation.AnimatedContent(
                    targetState = detail,
                    transitionSpec = {
                        if (targetState != null) {
                            (androidx.compose.animation.slideInHorizontally(softSpring()) { it / 4 } + androidx.compose.animation.fadeIn(softSpring()))
                                .togetherWith(androidx.compose.animation.fadeOut(softSpring()))
                        } else {
                            androidx.compose.animation.fadeIn(softSpring())
                                .togetherWith(androidx.compose.animation.slideOutHorizontally(softSpring()) { it / 4 } + androidx.compose.animation.fadeOut(softSpring()))
                        }
                    },
                    label = "detail",
                ) { d ->
                    if (showCalendar) {
                        app.pulse.ui.CalendarPageScreen(vm)
                    } else if (d != null) {
                        Box(Modifier.fillMaxSize().swipeHorizontal(onRight = { detailName = null })) {
                            MetricDetailScreen(d, vm, onBack = { detailName = null })
                        }
                    } else {
                        MainTabs(vm, pagerState, requestPermissions, requestWritePermissions, onOpenCoachSettings = { showSettings = true; settingsPage = "coach" }, onOpenSport = { tab = 2 }) { detailName = it.name }
                    }
                }
            }
            }
            if (err != null) {
                app.pulse.ui.ErrorNote(
                    err, vm::dismissError,
                    Modifier.align(Alignment.BottomCenter).padding(12.dp),
                )
            }
        }
    }
    }
}

/**
 * Sfondo dell'app: in Salute prende una velatura del colore della scheda aperta, in Sport quella dell'allenamento. È a parte così il cambio di pagina
 * ricompone solo lo sfondo e non tutta l'app.
 */
@Composable
private fun TopicBackground(vm: MainViewModel, pagerState: androidx.compose.foundation.pager.PagerState, plain: Boolean) {
    val target = when {
        !plain && pagerState.currentPage == 1 -> app.pulse.ui.pageTint(app.pulse.ui.healthColor(vm.healthSection))
        !plain && pagerState.currentPage == 2 -> app.pulse.ui.pageTint(app.pulse.ui.C.strain)
        else -> app.pulse.ui.C.bg
    }
    val color by androidx.compose.animation.animateColorAsState(target, label = "topic-bg")
    AuroraBackground(color = color)
}

@Composable
private fun MainTabs(
    vm: MainViewModel,
    pagerState: androidx.compose.foundation.pager.PagerState,
    requestPermissions: () -> Unit,
    requestWritePermissions: () -> Unit,
    onOpenCoachSettings: () -> Unit,
    onOpenSport: () -> Unit,
    onOpenDetail: (TrendMetric) -> Unit,
) {
    // Le altre schermate si costruiscono a una a una poco dopo l'apertura: così, passando da Oggi a Coach, Cibo e le altre
    // sono già pronte e non si costruiscono mentre scorrono (era lo scatto su Cibo).
    var preload by androidx.compose.runtime.remember { androidx.compose.runtime.mutableIntStateOf(0) }
    androidx.compose.runtime.LaunchedEffect(Unit) {
        while (preload < 4) {
            kotlinx.coroutines.delay(if (preload == 0) 1200L else 450L)
            preload++
        }
    }
    androidx.compose.foundation.pager.HorizontalPager(
        state = pagerState,
        modifier = Modifier.fillMaxSize(),
        beyondViewportPageCount = preload,
        key = { it },
    ) { t ->
        Box(Modifier.fillMaxSize()) {
            when (t) {
                0 -> TodayScreen(vm, requestPermissions, onOpenDetail, onOpenSport)
                1 -> app.pulse.ui.HealthScreen(vm, requestPermissions, onOpenDetail)
                2 -> WorkoutsScreen(vm, requestPermissions, requestWritePermissions)
                3 -> NutritionScreen(vm)
                else -> CoachScreen(vm, onOpenCoachSettings)
            }
        }
    }
}

/** Molla senza rimbalzo (smorzamento 1.0): parte dal valore attuale, quindi la transizione si può invertire a metà. */
private fun <T> softSpring() = androidx.compose.animation.core.spring<T>(
    dampingRatio = androidx.compose.animation.core.Spring.DampingRatioNoBouncy,
    stiffness = androidx.compose.animation.core.Spring.StiffnessMediumLow,
)
