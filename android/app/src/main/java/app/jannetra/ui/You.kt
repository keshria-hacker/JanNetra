package app.jannetra.ui

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.clickable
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
    val saved = all.filter { it.id.toString() in p.saved }
    val copiedMsg = stringResource(R.string.copied)

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp)) {
        ScreenTitle(stringResource(R.string.profile_title))
        Surface(shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surface) {
            Column(Modifier.fillMaxWidth().padding(Space.l)) {
                Text(stringResource(R.string.you_alias), style = MaterialTheme.typography.labelLarge, color = muted)
                Text(p.alias, style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(vertical = Space.xs))
                Text(stringResource(R.string.alias_note), style = MaterialTheme.typography.bodySmall, color = muted)
                TextButton(onClick = vm::rerollAlias) { Text(stringResource(R.string.new_name)) }
            }
        }
        History(vm)
        ConnectionDetails(vm)
        SectionLabel(stringResource(R.string.sec_saved))
        if (saved.isEmpty()) Text(stringResource(R.string.saved_empty), color = muted)
        saved.forEach { r ->
            Text(r.title, Modifier.fillMaxWidth().clickable { onOpen(r.id) }.padding(vertical = 10.dp), fontWeight = FontWeight.Medium)
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        }

        SectionLabel(stringResource(R.string.updates))
        Text(stringResource(R.string.update_info, app.jannetra.BuildConfig.VERSION_NAME),
            style = MaterialTheme.typography.bodyMedium, color = muted)
        if (app.jannetra.BuildConfig.API_BASE_URL.isNotBlank()) {
            SwitchRow(stringResource(R.string.auto_update), null, p.autoUpdate) { vm.setFlag(Keys.autoUpdate, it) }
        }
        OutlinedButton(onClick = vm.updater::check, modifier = Modifier.padding(top = Space.s)) {
            Text(stringResource(R.string.check_updates))
        }

        SectionLabel(stringResource(R.string.sec_settings))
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
        Spacer(Modifier.height(8.dp))
        Text(stringResource(R.string.home_city))
        Spacer(Modifier.height(6.dp))
        ChipGroup(Cities, p.home) { vm.setHome(it) }

        SectionLabel(stringResource(R.string.city_follow))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(Space.s)) {
            Cities.forEach { city ->
                FilterChip(selected = city in p.follow, onClick = { vm.toggle(Keys.follow, city) }, label = { Text(city) })
            }
        }
        SectionLabel(stringResource(R.string.sec_help))
        Text(stringResource(R.string.help_text), color = muted, style = MaterialTheme.typography.bodyMedium)
        Spacer(Modifier.height(8.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Button(onClick = { ctx.startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:112"))) }) { Text(stringResource(R.string.call_112)) }
            OutlinedButton(onClick = { openUrl(ctx, "https://rtionline.gov.in") }) { Text(stringResource(R.string.rti_online)) }
            OutlinedButton(onClick = { openUrl(ctx, "https://cvc.gov.in") }) { Text(stringResource(R.string.cvc)) }
        }
        Text(stringResource(R.string.hide_hint), color = muted, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 12.dp))

        SectionLabel(stringResource(R.string.sec_data))
        OutlinedButton(onClick = {
            copyText(ctx, "${p.alias}\n\n" + mine.joinToString("\n\n---\n\n") { "${it.title}\n${it.body}" })
            say(copiedMsg)
        }) { Text(stringResource(R.string.copy_reports)) }
        TextButton(enabled = !vm.sending.value, onClick = { confirm = "reports" }) { Text(stringResource(R.string.delete_reports), color = MaterialTheme.colorScheme.error) }
        TextButton(enabled = !vm.sending.value, onClick = { confirm = "account" }) { Text(stringResource(R.string.delete_account), color = MaterialTheme.colorScheme.error) }
        Spacer(Modifier.height(24.dp))
    }

    confirm?.let { kind ->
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
private fun SwitchRow(title: String, sub: String?, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title)
            if (sub != null) Text(sub, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

@Composable
private fun History(vm: AppViewModel) {
    val revision by vm.historyRevision.collectAsStateWithLifecycle()
    val busy by vm.withdrawing.collectAsStateWithLifecycle()
    var pending by remember { mutableStateOf<Long?>(null) }
    var rows by remember { mutableStateOf<List<Submission>?>(null) }
    var loading by remember { mutableStateOf(true) }
    var limit by remember { mutableIntStateOf(3) }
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
    items.orEmpty().take(limit).forEach { row ->
        Row(Modifier.fillMaxWidth().padding(vertical = Space.s), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("#${row.id}  ·  ${row.city} / ${row.category}", style = MaterialTheme.typography.titleMedium)
                Text(when {
                    row.hidden == 0 -> stringResource(R.string.published, Status.entries[row.status.coerceIn(0, 3)].label())
                    row.reviewed == 0 -> stringResource(R.string.private_review)
                    else -> stringResource(R.string.private_hidden)
                }, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            TextButton(onClick = { pending = row.id }, enabled = !busy && !loading) { Text(stringResource(R.string.withdraw)) }
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
    }
    if (items.orEmpty().size > limit) TextButton(onClick = { limit += 5 }) { Text(stringResource(R.string.show_more)) }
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
