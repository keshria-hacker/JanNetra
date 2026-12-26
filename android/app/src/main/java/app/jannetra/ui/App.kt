package app.jannetra.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Add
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.jannetra.BuildConfig
import app.jannetra.R
import app.jannetra.data.Cities
import app.jannetra.data.UserPrefs
import kotlinx.coroutines.launch

enum class Dest(val label: Int, val icon: ImageVector) {
    Feed(R.string.tab_feed, Icons.AutoMirrored.Filled.List),
    Explore(R.string.tab_explore, Icons.Filled.Place),
    Report(R.string.tab_report, Icons.Filled.Add),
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
    } ?: UpdateDialog(vm, say)

    BackHandler(enabled = tab != Dest.Feed) { tab = Dest.Feed }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            Column {
                TopBar { vm.covered.value = true }
                if (BuildConfig.CLOUD_TEST) {
                    Text(
                        stringResource(R.string.cloud_warning),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier.fillMaxWidth()
                            .background(MaterialTheme.colorScheme.errorContainer)
                            .padding(horizontal = Space.l, vertical = Space.s),
                    )
                }
            }
        },
        snackbarHost = { SnackbarHost(snack) },
        bottomBar = {
            NavigationBar(containerColor = MaterialTheme.colorScheme.surface) {
                Dest.entries.forEach { d ->
                    NavigationBarItem(
                        selected = tab == d,
                        onClick = { tab = d },
                        icon = {
                            if (d == Dest.Report) {
                                Box(Modifier.size(52.dp, 34.dp).background(MaterialTheme.colorScheme.primary,
                                    MaterialTheme.shapes.medium), contentAlignment = Alignment.Center) {
                                    Icon(d.icon, null, tint = MaterialTheme.colorScheme.onPrimary)
                                }
                            } else if (d == Dest.Alerts && unread > 0) {
                                BadgedBox(badge = { Badge { Text(unread.toString()) } }) {
                                    Icon(d.icon, contentDescription = stringResource(R.string.inbox_count, unread))
                                }
                            } else Icon(d.icon, contentDescription = null)
                        },
                        colors = NavigationBarItemDefaults.colors(
                            indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                            selectedIconColor = MaterialTheme.colorScheme.onPrimaryContainer,
                            selectedTextColor = MaterialTheme.colorScheme.primary,
                        ),
                        label = { Text(stringResource(d.label)) },
                    )
                }
            }
        },
    ) { pad ->
        Box(Modifier.padding(pad).fillMaxSize()) {
            tabs.SaveableStateProvider(tab) { when (tab) {
                Dest.Feed -> FeedScreen(vm, onResumeDraft = { tab = Dest.Report }, onOpen = { openId = it })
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
    openId?.let { id -> DetailSheet(id, vm, p, say) { openId = null } }
}

@Composable
private fun TopBar(onHide: () -> Unit) {
    Surface(color = MaterialTheme.colorScheme.background) {
        Row(
            Modifier.statusBarsPadding().fillMaxWidth().padding(start = 16.dp, end = 8.dp, top = 8.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Wordmark()
            Spacer(Modifier.weight(1f))
            TextButton(onClick = onHide) { Text(stringResource(R.string.hide)) }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun Onboarding(p: UserPrefs, vm: AppViewModel) {
    var step by rememberSaveable { mutableIntStateOf(1) }
    var city by rememberSaveable { mutableStateOf<String?>(null) }
    Column(Modifier.fillMaxSize().systemBarsPadding().verticalScroll(rememberScrollState()).padding(24.dp)) {
        Wordmark()
        Spacer(Modifier.height(36.dp))
        LinearProgressIndicator(progress = { step / 2f }, modifier = Modifier.fillMaxWidth())
        Spacer(Modifier.height(Space.m))
        BackHandler(enabled = step == 2) { step = 1 }
        Text(stringResource(R.string.step_of, step, 2), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(16.dp))
        if (step == 1) {
            Text(stringResource(R.string.onb_city_title), style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(8.dp))
            Text(stringResource(R.string.onb_city_sub), color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(20.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Cities.forEach { c -> FilterChip(selected = city == c, onClick = { city = c }, label = { Text(c) }) }
            }
            Spacer(Modifier.height(28.dp))
            Button(onClick = { step = 2 }, enabled = city != null, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.next)) }
            TextButton(onClick = { city = null; step = 2 }, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.skip)) }
        } else {
            Text(stringResource(R.string.you_are, p.alias), style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(8.dp))
            Text(stringResource(R.string.onb_promise), color = MaterialTheme.colorScheme.onSurfaceVariant)
            TextButton(onClick = { vm.rerollAlias() }) { Text(stringResource(R.string.new_name)) }
            Spacer(Modifier.height(20.dp))
            Button(onClick = { vm.finishOnboarding(city) }, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.start)) }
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
