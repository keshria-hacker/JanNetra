package app.jannetra.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Edit
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Place
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.jannetra.BuildConfig
import app.jannetra.R
import app.jannetra.data.UserPrefs
import kotlinx.coroutines.launch

enum class Dest(val label: Int, val icon: ImageVector) {
    Feed(R.string.tab_feed, Icons.AutoMirrored.Filled.List),
    Explore(R.string.tab_explore, Icons.Filled.Place),
    Report(R.string.tab_report, Icons.Filled.Edit),
    Alerts(R.string.tab_alerts, Icons.Filled.Notifications),
    You(R.string.tab_you, Icons.Filled.Person),
}

@Composable
fun JanApp(vm: AppViewModel) {
    val prefs by vm.prefs.collectAsStateWithLifecycle()
    val covered by vm.covered.collectAsStateWithLifecycle()
    val endingSession by vm.endingSession.collectAsStateWithLifecycle()
    val sessionExpired by vm.sessionExpired.collectAsStateWithLifecycle()
    val sessionError by vm.sessionError.collectAsStateWithLifecycle()
    val p = prefs
    val screens = rememberSaveableStateHolder()
    JanTheme(p?.theme ?: "auto", p?.bigText ?: false) {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            if (!covered) sessionError?.let { message ->
                val dismiss = { vm.sessionError.value = null }
                AlertDialog(
                    onDismissRequest = dismiss,
                    text = { Text(stringResource(message)) },
                    confirmButton = { TextButton(onClick = dismiss) { Text(stringResource(R.string.got_it)) } },
                )
            }
            when {
                p == null -> Unit
                covered -> CoverScreen { vm.covered.value = false }
                endingSession -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
                sessionExpired -> SessionRecovery(vm)
                !p.onboarded -> Onboarding(p, vm)
                else -> screens.SaveableStateProvider("main") { MainShell(p, vm) }
            }
        }
    }
}

@Composable
fun MainShell(p: UserPrefs, vm: AppViewModel) {
    var tab by rememberSaveable { mutableStateOf(Dest.Feed) }
    var openId by rememberSaveable { mutableStateOf<Long?>(null) }
    val snack = remember { SnackbarHostState() }
    val tabs = rememberSaveableStateHolder()
    val scope = rememberCoroutineScope()
    val say: (String) -> Unit = { m -> scope.launch { snack.showSnackbar(m) } }
    val ctx = LocalContext.current
    LaunchedEffect(Unit) { vm.events.collect { say(ctx.getString(it)) } }

    var tracking by remember { mutableStateOf<Long?>(null) }
    var guide by rememberSaveable { mutableStateOf(false) }
    var history by rememberSaveable { mutableStateOf(false) }
    val wide = LocalConfiguration.current.screenWidthDp >= 720
    val notices by vm.alerts.collectAsStateWithLifecycle()
    val unread = notices.count { it.key !in p.readAlerts }
    val receipt by vm.receipt.collectAsStateWithLifecycle()
    receipt?.let { number ->
        val done = {
            vm.receipt.value = null
            if (tab == Dest.Report) tab = Dest.Feed
        }
        AlertDialog(
            onDismissRequest = done,
            title = { Text(stringResource(R.string.receipt_title, number)) },
            text = { Text(stringResource(R.string.receipt_detail)) },
            confirmButton = {
                Button(onClick = { done(); openId = null; tracking = number }) {
                    Text(stringResource(R.string.my_reports))
                }
            },
            dismissButton = { TextButton(onClick = done) { Text(stringResource(R.string.got_it)) } },
        )
    } ?: tracking?.let { id ->
        TrackingSheet(vm, id) { tracking = null }
    } ?: when {
        guide -> GuideSheet(close = { guide = false },
            write = { guide = false; tab = Dest.Report },
            track = { guide = false; history = true })
        history -> TrackingSheet(vm, null) { history = false }
        else -> UpdateDialog(vm, say)
    }

    BackHandler(enabled = tab != Dest.Feed) { tab = Dest.Feed }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            Column {
                TopBar(onGuide = { guide = true }, onHide = { vm.covered.value = true })
                if (BuildConfig.CLOUD_TEST) TestNotice() else HorizontalDivider()
            }
        },
        snackbarHost = { SnackbarHost(snack) },
        bottomBar = {
            if (!wide) {
                NavigationBar(containerColor = MaterialTheme.colorScheme.surface, tonalElevation = 0.dp) {
                    Dest.entries.forEach { d ->
                        NavigationBarItem(
                            selected = tab == d, onClick = { tab = d },
                            icon = { DestinationIcon(d, unread) },
                            colors = NavigationBarItemDefaults.colors(
                                indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                                selectedIconColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                selectedTextColor = MaterialTheme.colorScheme.primary),
                            label = { DestinationLabel(d) },
                        )
                    }
                }
            }
        },
    ) { pad ->
        Row(Modifier.padding(pad).consumeWindowInsets(pad).fillMaxSize()) {
            if (wide) {
                NavigationRail(containerColor = MaterialTheme.colorScheme.surface, windowInsets = WindowInsets(0)) {
                    Column(Modifier.verticalScroll(rememberScrollState())) {
                        Dest.entries.forEach { d ->
                            NavigationRailItem(tab == d, { tab = d },
                                icon = { DestinationIcon(d, unread) },
                                label = { DestinationLabel(d) })
                        }
                    }
                }
            }
            Box(Modifier.weight(1f).fillMaxHeight(), contentAlignment = Alignment.TopCenter) {
                Box(Modifier.widthIn(max = 720.dp).fillMaxSize()) {
                    tabs.SaveableStateProvider(tab) { when (tab) {
                        Dest.Feed -> FeedScreen(vm, track = { history = true }, onResumeDraft = { tab = Dest.Report }, onOpen = { openId = it })
                        Dest.Explore -> ExploreScreen(vm) { filter ->
                            vm.filter.value = filter
                            tab = Dest.Feed
                        }
                        Dest.Report -> NewReportScreen(vm, p, onOpen = { openId = it })
                        Dest.Alerts -> AlertsScreen(vm, p.readAlerts) { tracking = it }
                        Dest.You -> YouScreen(vm, p, onOpen = { openId = it }, say = say)
                    } }
                }
            }
        }
    }
    openId?.let { id -> DetailSheet(id, vm, p, say) { openId = null } }
}

@Composable
private fun DestinationLabel(d: Dest) {
    // Fit each label independently so all five destinations keep a visible name.
    BasicText(stringResource(d.label), maxLines = 1,
        style = LocalTextStyle.current.copy(color = LocalContentColor.current),
        autoSize = TextAutoSize.StepBased(minFontSize = 7.sp, maxFontSize = 12.sp, stepSize = 0.5.sp))
}

@Composable
private fun DestinationIcon(d: Dest, unread: Int) {
    if (d == Dest.Alerts && unread > 0) {
        BadgedBox(badge = { Badge { Text(unread.toString()) } }) {
            Icon(d.icon, stringResource(R.string.inbox_count, unread))
        }
    } else Icon(d.icon, null)
}

@Composable
private fun TopBar(onGuide: () -> Unit, onHide: () -> Unit) {
    Surface(color = MaterialTheme.colorScheme.background) {
        Row(
            Modifier.statusBarsPadding().fillMaxWidth().padding(start = 16.dp, end = 8.dp, top = 4.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val width = LocalConfiguration.current.screenWidthDp / LocalDensity.current.fontScale
            Box(Modifier.weight(1f)) { Wordmark(showName = width >= 270) }
            if (width >= 340 || width < 270) {
                TextButton(onClick = onGuide) {
                    Icon(Icons.Filled.Info, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(Space.xs))
                    Text(stringResource(R.string.guide))
                }
            } else IconButton(onClick = onGuide) { Icon(Icons.Filled.Info, stringResource(R.string.guide)) }
            TextButton(onClick = onHide) { Text(stringResource(R.string.hide)) }
        }
    }
}

/** A plain notes screen. Tap the title 3 times to return. */
@Composable
fun CoverScreen(onExit: () -> Unit) {
    var taps by remember { mutableIntStateOf(0) }
    var last by remember { mutableLongStateOf(0L) }
    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surface).systemBarsPadding().padding(24.dp)) {
        Text(
            "Notes",
            style = MaterialTheme.typography.headlineSmall,
            modifier = Modifier.clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {
                val now = System.currentTimeMillis()
                taps = if (now - last < 1200) taps + 1 else 1
                last = now
                if (taps >= 3) { taps = 0; onExit() }
            },
        )
        Spacer(Modifier.height(12.dp))
        Text("Milk, eggs, bread.\nCall Sharma ji about the electricity bill.\nRecharge the phone on Friday.", lineHeight = MaterialTheme.typography.bodyLarge.lineHeight * 1.4f)
    }
}
