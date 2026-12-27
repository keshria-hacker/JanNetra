package app.jannetra.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.jannetra.R
import app.jannetra.data.InboxItem
import java.text.DateFormat
import java.util.Date

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AlertsScreen(vm: AppViewModel, read: Set<String>, onTrack: (Long) -> Unit) {
    val notices by vm.alerts.collectAsStateWithLifecycle()
    val status by vm.sync.collectAsStateWithLifecycle()
    var unreadOnly by rememberSaveable { mutableStateOf(false) }
    var report by remember { mutableStateOf<Long?>(null) }
    val numbers = remember(notices) { notices.associate { it.key to alertReceipt(it.notice.text) } }
    val counts = remember(numbers) { numbers.values.groupingBy { it }.eachCount() }
    val scoped = notices.filter { report == null || numbers[it.key] == report }
    val unread = scoped.filterNot { it.key in read }
    val visible = if (unreadOnly) unread else scoped
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(horizontal = Space.l, vertical = Space.s)) {
        item(key = "heading") {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.weight(1f)) { ScreenTitle(stringResource(R.string.tab_alerts)) }
                TextButton(onClick = vm::refresh, enabled = !status.refreshing) {
                    Text(stringResource(R.string.refresh_data))
                }
            }
            if (status.refreshing) LinearProgressIndicator(Modifier.fillMaxWidth())
            SyncNotice(status.refreshing, status.alertsIssue, vm::refresh)
            if (notices.isNotEmpty() || report != null) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(Space.s)) {
                    FilterChip(unreadOnly, { unreadOnly = !unreadOnly },
                        { Text(stringResource(R.string.inbox_count, unread.size)) })
                    report?.let { number ->
                        InputChip(true, { report = null }, { Text(stringResource(R.string.clear_thread, number)) })
                    }
                    if (unread.isNotEmpty()) {
                        TextButton(onClick = { vm.markAlerts(unread.mapTo(mutableSetOf()) { it.key }, true) }) {
                            Text(stringResource(if (report == null) R.string.read_all else R.string.read_thread))
                        }
                    }
                }
            }
            if (visible.isEmpty() && !status.refreshing && status.alertsIssue == null) {
                if (unreadOnly || report != null) {
                    EmptyState(stringResource(if (unreadOnly) R.string.caught_up else R.string.no_thread))
                    TextButton(onClick = { unreadOnly = false; report = null }) { Text(stringResource(R.string.all_alerts)) }
                } else EmptyState(stringResource(R.string.alerts_empty), stringResource(R.string.alerts_hint))
            }
        }
        items(visible, key = { it.key }) { item ->
            val number = numbers[item.key]
            NoticeRow(item, item.key !in read, number,
                showThread = report == null && number != null && (counts[number] ?: 0) > 1,
                onFilter = { report = number; unreadOnly = false },
                onRead = { vm.markAlerts(setOf(item.key), it) },
                onTrack = onTrack)
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun NoticeRow(
    item: InboxItem, unread: Boolean, number: Long?, showThread: Boolean,
    onFilter: () -> Unit, onRead: (Boolean) -> Unit, onTrack: (Long) -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val text = MaterialTheme.typography
    Column(Modifier.fillMaxWidth().padding(top = Space.l)) {
        val track = if (number == null) Modifier else Modifier.clickable {
            onRead(true)
            onTrack(number)
        }
        Column(track.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Space.xs)) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(Space.m)) {
                if (unread) Text(stringResource(R.string.unread), color = colors.primary, style = text.labelLarge)
                if (item.notice.createdAt > 0) {
                    val date = remember(item.notice.createdAt) {
                        DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(item.notice.createdAt))
                    }
                    Text(date, style = text.bodySmall, color = colors.onSurfaceVariant)
                }
            }
            Text(noticeText(item.notice.text, number), style = if (unread) text.titleMedium else text.bodyLarge)
            if (number != null) Text(stringResource(R.string.track_number, number),
                style = text.labelLarge, color = colors.primary)
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(Space.s)) {
            TextButton(onClick = { onRead(unread) }) {
                Text(stringResource(if (unread) R.string.mark_read else R.string.mark_unread))
            }
            if (showThread) TextButton(onClick = onFilter) { Text(stringResource(R.string.related_alerts)) }
        }
    }
}

// Servers through 0.4.3 send English sentences. Translate only exact known templates.
@Composable
private fun noticeText(message: String, number: Long?): String {
    if (number == null) return message
    val prefix = "Report #$number"
    return when (message) {
        "$prefix is private pending review." -> stringResource(R.string.notice_pending, number)
        "$prefix is now public." -> stringResource(R.string.notice_public, number)
        "$prefix is hidden." -> stringResource(R.string.notice_hidden, number)
        "$prefix is awaiting a second review." -> stringResource(R.string.notice_second, number)
        "$prefix remains private after a second review." -> stringResource(R.string.notice_kept, number)
        "$prefix was reviewed. Check My reports for details." -> stringResource(R.string.notice_reviewed, number)
        "Someone commented on report #$number." -> stringResource(R.string.notice_comment, number)
        "$prefix · In review" -> stringResource(R.string.notice_status, number, stringResource(R.string.st_review))
        "$prefix · Verified" -> stringResource(R.string.notice_status, number, stringResource(R.string.st_verified))
        "$prefix · Sent to authority" -> stringResource(R.string.notice_status, number, stringResource(R.string.st_sent))
        "$prefix · Action taken" -> stringResource(R.string.notice_status, number, stringResource(R.string.st_action))
        else -> message
    }
}
