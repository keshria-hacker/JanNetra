package app.jannetra.ui

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.clickable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.semantics.Role
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.jannetra.R
import app.jannetra.data.*

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun YouScreen(vm: AppViewModel, p: UserPrefs, onOpen: (Long) -> Unit, say: (String) -> Unit) {
    val ctx = LocalContext.current
    val all by vm.reports.collectAsStateWithLifecycle()
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    var confirm by remember { mutableStateOf<String?>(null) }
    val mine = all.filter { it.mine }
    val saved = remember(p.saved) { p.saved.mapNotNull { it.toLongOrNull() }.sortedDescending() }
    val noDialer = stringResource(R.string.dial_missing)
    val copiedMsg = stringResource(R.string.copied)

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp)) {
        ScreenTitle(stringResource(R.string.profile_title))
        History(vm)
        Spacer(Modifier.height(Space.l))
        SettingsGroup(R.string.sec_saved) {
            if (saved.isEmpty()) Text(stringResource(R.string.saved_empty), color = muted)
            if (saved.isNotEmpty()) {
                val loaded = remember(all) { all.associateBy { it.id } }
                var limit by remember { mutableIntStateOf(3) }
                if (saved.any { it !in loaded }) Text(stringResource(R.string.saved_lookup_note),
                    color = muted, style = MaterialTheme.typography.bodySmall)
                saved.take(limit).forEach { id ->
                    key(id) {
                        val row = loaded[id]
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.weight(1f)) {
                                if (row != null) Text("#$id  ·  ${row.title}",
                                    Modifier.fillMaxWidth().clickable { onOpen(id) }.padding(vertical = Space.l),
                                    fontWeight = FontWeight.Medium)
                                else LookupButton(id, vm, onOpen)
                            }
                            TextButton(onClick = { vm.toggle(Keys.saved, id.toString()) }) {
                                Text(stringResource(R.string.remove_saved))
                            }
                        }
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    }
                }
                if (limit < saved.size) TextButton(onClick = { limit += 5 }) { Text(stringResource(R.string.show_more)) }
                if (limit > 3) TextButton(onClick = { limit = 3 }) { Text(stringResource(R.string.show_less)) }
            }
        }
        SettingsGroup(R.string.settings_font) {
            Text(stringResource(R.string.theme))
            Spacer(Modifier.height(6.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("auto" to R.string.th_auto, "light" to R.string.th_light, "dark" to R.string.th_dark).forEach { (k, l) ->
                    FilterChip(selected = p.theme == k, onClick = { vm.setTheme(k) }, label = { Text(stringResource(l)) })
                }
            }
            SwitchRow(stringResource(R.string.large_text), null, p.bigText) { vm.setFlag(Keys.bigText, it) }
            SectionLabel(stringResource(R.string.privacy_controls))
            SwitchRow(stringResource(R.string.auto_hide), stringResource(R.string.auto_hide_sub), p.autoHide) { vm.setFlag(Keys.autoHide, it) }
            SwitchRow(stringResource(R.string.block_shots), stringResource(R.string.block_shots_sub), p.blockShots) { vm.setFlag(Keys.blockShots, it) }
        }
        SettingsGroup(R.string.settings_places) {
            Spacer(Modifier.height(8.dp))
            Text(stringResource(R.string.home_city))
            Spacer(Modifier.height(6.dp))
            PlacePicker(vm, p.home, vm::setHome)

            SectionLabel(stringResource(R.string.city_follow))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(Space.s)) {
                (Cities + p.follow + p.home).distinct().filter { it != NO_PLACE }.forEach { city ->
                    FilterChip(selected = city in p.follow, onClick = { vm.toggle(Keys.follow, city) }, label = { Text(areaLabel(city)) })
                }
            }
            PlacePicker(vm, null) { if (it != NO_PLACE && it !in p.follow) vm.toggle(Keys.follow, it) }
        }
        SettingsGroup(R.string.settings_alias) {
            Surface(shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surface) {
                Column(Modifier.fillMaxWidth().padding(Space.l)) {
                    Text(stringResource(R.string.you_alias), style = MaterialTheme.typography.labelLarge, color = muted)
                    Text(p.alias, style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(vertical = Space.xs))
                    Text(stringResource(R.string.alias_note), style = MaterialTheme.typography.bodySmall, color = muted)
                    TextButton(onClick = vm::rerollAlias) { Text(stringResource(R.string.new_name)) }
                }
            }
        }
        SettingsGroup(R.string.settings_service) {
            ConnectionDetails(vm)
            SectionLabel(stringResource(R.string.updates))
            Text(stringResource(R.string.update_info, app.jannetra.BuildConfig.VERSION_NAME),
                style = MaterialTheme.typography.bodyMedium, color = muted)
            if (app.jannetra.BuildConfig.API_BASE_URL.isNotBlank()) {
                SwitchRow(stringResource(R.string.auto_update), null, p.autoUpdate) { vm.setFlag(Keys.autoUpdate, it) }
            }
            OutlinedButton(onClick = vm.updater::check, modifier = Modifier.padding(top = Space.s)) {
                Text(stringResource(R.string.check_updates))
            }
        }
        SettingsGroup(R.string.sec_help) {
            Text(stringResource(R.string.global_help), color = muted, style = MaterialTheme.typography.bodyMedium)
            if (indianPlace(p.home)) {
                Text(stringResource(R.string.help_text), color = muted, style = MaterialTheme.typography.bodyMedium)
                Spacer(Modifier.height(8.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Button(onClick = {
                        try {
                            ctx.startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:112")))
                        } catch (_: android.content.ActivityNotFoundException) {
                            say(noDialer)
                        }
                    }) { Text(stringResource(R.string.call_112)) }
                    OutlinedButton(onClick = { openUrl(ctx, "https://rtionline.gov.in") }) { Text(stringResource(R.string.rti_online)) }
                    OutlinedButton(onClick = { openUrl(ctx, "https://cvc.gov.in") }) { Text(stringResource(R.string.cvc)) }
                }
            }
            Text(stringResource(R.string.hide_hint), color = muted, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 12.dp))
        }
        SettingsGroup(R.string.sec_data) {
            OutlinedButton(enabled = mine.isNotEmpty(), onClick = { confirm = "copy" }) {
                Text(stringResource(R.string.copy_reports))
            }
            TextButton(enabled = !vm.sending.value, onClick = { confirm = "reports" }) { Text(stringResource(R.string.delete_reports), color = MaterialTheme.colorScheme.error) }
            TextButton(enabled = !vm.sending.value, onClick = { confirm = "account" }) { Text(stringResource(R.string.delete_account), color = MaterialTheme.colorScheme.error) }
        }
        Spacer(Modifier.height(24.dp))
    }

    if (confirm == "copy") {
        AlertDialog(
            onDismissRequest = { confirm = null },
            title = { Text(stringResource(R.string.copy_reports)) },
            text = { Text(stringResource(R.string.copy_notice)) },
            confirmButton = {
                TextButton(enabled = mine.isNotEmpty(), onClick = {
                    confirm = null
                    copyText(ctx, mine.joinToString("\n\n---\n\n") { "#${it.id}\n${it.body}" })
                    say(copiedMsg)
                }) { Text(stringResource(R.string.copy_reports)) }
            },
            dismissButton = { TextButton(onClick = { confirm = null }) { Text(stringResource(R.string.cancel)) } },
        )
    } else confirm?.let { kind ->
        AlertDialog(
            onDismissRequest = { confirm = null },
            title = { Text(stringResource(if (kind == "account") R.string.delete_account else R.string.delete_reports)) },
            text = { Text(stringResource(if (kind == "account") R.string.confirm_account_body else R.string.confirm_reports_body)) },
            confirmButton = {
                TextButton(onClick = {
                    if (kind == "account") vm.deleteAccount() else vm.deleteMine()
                    confirm = null
                }) { Text(stringResource(R.string.delete), color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { confirm = null }) { Text(stringResource(R.string.cancel)) } },
        )
    }
}

@Composable
private fun SettingsGroup(title: Int, content: @Composable ColumnScope.() -> Unit) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
    Row(Modifier.fillMaxWidth().clickable(role = Role.Button,
        onClickLabel = stringResource(if (expanded) R.string.show_less else R.string.show_more)) {
        expanded = !expanded
    }.heightIn(min = 60.dp).padding(vertical = Space.s), verticalAlignment = Alignment.CenterVertically) {
        Text(stringResource(title), Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
        Icon(if (expanded) Icons.Filled.KeyboardArrowUp else Icons.Filled.KeyboardArrowDown, null)
    }
    if (expanded) Column(Modifier.fillMaxWidth().padding(bottom = Space.l), content = content)
}

@Composable
internal fun SwitchRow(title: String, sub: String?, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().toggleable(checked, role = Role.Switch, onValueChange = onChange)
        .heightIn(min = 56.dp).padding(vertical = Space.s), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f).padding(end = Space.m)) {
            Text(title)
            if (sub != null) Text(sub, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked = checked, onCheckedChange = null)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun TrackingSheet(vm: AppViewModel, number: Long?, close: () -> Unit) {
    ModalBottomSheet(onDismissRequest = close, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.verticalScroll(rememberScrollState()).navigationBarsPadding().imePadding().padding(horizontal = Space.l)) {
            History(vm, number?.let { "#$it" }.orEmpty())
            OutlinedButton(onClick = close, modifier = Modifier.fillMaxWidth().padding(vertical = Space.m)) {
                Text(stringResource(R.string.done))
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun History(vm: AppViewModel, initialQuery: String = "") {
    val revision by vm.historyRevision.collectAsStateWithLifecycle()
    val busy by vm.withdrawing.collectAsStateWithLifecycle()
    var appeal by remember { mutableStateOf<Submission?>(null) }
    var pending by remember { mutableStateOf<Long?>(null) }
    var rows by remember { mutableStateOf<List<Submission>?>(null) }
    var loading by remember { mutableStateOf(true) }
    var query by remember(initialQuery) { mutableStateOf(initialQuery) }
    var selected by remember { mutableStateOf<Visibility?>(null) }
    var limit by remember(query, selected) { mutableIntStateOf(3) }
    LaunchedEffect(revision) {
        loading = true
        rows = vm.history()
        loading = false
    }
    Row(Modifier.fillMaxWidth().padding(top = Space.l), verticalAlignment = Alignment.CenterVertically) {
        Text(stringResource(R.string.my_reports), style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
        TextButton(enabled = !busy && !loading, onClick = { vm.historyRevision.value++ }) {
            Text(stringResource(R.string.refresh_data))
        }
    }
    val items = rows
    if (loading || busy) LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
    val hint = when {
        loading -> R.string.history_note
        items == null -> R.string.history_unavailable
        items.isEmpty() -> R.string.history_empty
        else -> R.string.history_note
    }
    Text(stringResource(hint), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    val matches = items.orEmpty().findReports(query, selected, searchLabels(LocalContext.current.resources))
    if (!items.isNullOrEmpty()) {
        OutlinedTextField(
            value = query, onValueChange = { query = it.take(80) },
            label = { Text(stringResource(R.string.history_search)) },
            singleLine = true, modifier = Modifier.fillMaxWidth().padding(top = Space.s),
            trailingIcon = if (query.isEmpty()) null else {
                { TextButton(onClick = { query = "" }) { Text(stringResource(R.string.clear)) } }
            },
        )
        val counts = items.groupingBy { it.visibility }.eachCount()
        FlowRow(horizontalArrangement = Arrangement.spacedBy(Space.s)) {
            Visibility.entries.forEach { group ->
                if (group == Visibility.Restricted && group !in counts && selected != group) return@forEach
                val label = when (group) {
                    Visibility.Restricted -> R.string.group_restricted
                    Visibility.Public -> R.string.group_public
                    Visibility.Pending -> R.string.group_pending
                    Visibility.Hidden -> R.string.group_hidden
                }
                FilterChip(selected == group, onClick = { selected = if (selected == group) null else group },
                    label = { Text(stringResource(label, counts[group] ?: 0)) })
            }
        }
        if (matches.isEmpty()) {
            Text(stringResource(R.string.history_no_match), style = MaterialTheme.typography.bodyMedium)
            TextButton(onClick = { query = ""; selected = null }) { Text(stringResource(R.string.reset_search)) }
        }
    }
    matches.take(limit).forEach { row ->
        Row(Modifier.fillMaxWidth().padding(vertical = Space.s), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("#${row.id}  ·  ${areaLabel(row.city)} · ${optionLabel(row.category)}", style = MaterialTheme.typography.titleMedium)
                Text(when (row.visibility) {
                    Visibility.Restricted -> stringResource(if (row.reviewed == 1) R.string.restricted_done else R.string.restricted_wait)
                    Visibility.Public -> stringResource(R.string.published, Status.entries[row.status.coerceIn(0, 3)].label())
                    Visibility.Pending -> stringResource(if (row.appeal == 1) R.string.appeal_pending else R.string.private_review)
                    Visibility.Hidden -> stringResource(R.string.private_hidden)
                }, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            TextButton(onClick = { pending = row.id }, enabled = !busy && !loading) { Text(stringResource(R.string.withdraw)) }
        }
        if (row.hidden == 1 && row.reviewed == 1) {
            val reason = when (row.reason) {
                "recorded" -> R.string.reason_recorded
                "privacy" -> R.string.reason_privacy
                "details" -> R.string.reason_details
                "duplicate" -> R.string.reason_duplicate
                "scope" -> R.string.reason_scope
                "safety" -> R.string.reason_safety
                else -> null
            }
            reason?.let { Text(stringResource(it), style = MaterialTheme.typography.bodyMedium) }
            if (row.canAppeal) {
                OutlinedButton(onClick = { appeal = row }, enabled = !busy && !loading,
                    modifier = Modifier.padding(vertical = Space.s)) { Text(stringResource(R.string.request_review)) }
            } else if (row.appeal == 2) {
                Text(stringResource(R.string.review_complete), style = MaterialTheme.typography.labelLarge)
            }
            Spacer(Modifier.height(Space.s))
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
    }
    appeal?.let { row ->
        AlertDialog(onDismissRequest = { appeal = null },
            title = { Text(stringResource(R.string.appeal_title, row.id)) },
            text = { Text(stringResource(R.string.appeal_note)) },
            confirmButton = {
                TextButton(enabled = !busy && !loading, onClick = { appeal = null; vm.requestReview(row) }) {
                    Text(stringResource(R.string.request_review))
                }
            },
            dismissButton = { TextButton(onClick = { appeal = null }) { Text(stringResource(R.string.cancel)) } })
    }
    Row {
        if (matches.size > limit) TextButton(onClick = { limit += 5 }) { Text(stringResource(R.string.show_more)) }
        if (limit > 3) TextButton(onClick = { limit = 3 }) { Text(stringResource(R.string.show_less)) }
    }
    pending?.let { id ->
        AlertDialog(onDismissRequest = { pending = null },
            title = { Text(stringResource(R.string.withdraw_title, id)) },
            text = { Text(stringResource(R.string.withdraw_note)) },
            confirmButton = {
                TextButton(onClick = { pending = null; vm.withdraw(id) }) {
                    Text(stringResource(R.string.withdraw), color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = { TextButton(onClick = { pending = null }) { Text(stringResource(R.string.cancel)) } })
    }
}
