package app.jannetra.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.produceState
import app.jannetra.data.PublicStats
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.jannetra.R
import app.jannetra.data.Status

@Composable
fun StatCell(modifier: Modifier, value: String, label: String) {
    Column(
        modifier.clip(RoundedCornerShape(10.dp)).background(MaterialTheme.colorScheme.surface).padding(vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(value, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun BarRow(label: String, value: Int, max: Int, onClick: (() -> Unit)? = null) {
    val base = if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier
    Row(base.fillMaxWidth().heightIn(min = 48.dp).padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.width(112.dp), maxLines = 2, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyMedium)
        Box(Modifier.weight(1f).height(8.dp).clip(RoundedCornerShape(4.dp)).background(MaterialTheme.colorScheme.surfaceVariant)) {
            Box(Modifier.fillMaxWidth(value.toFloat() / max.coerceAtLeast(1)).fillMaxHeight().background(MaterialTheme.colorScheme.primary))
        }
        Text("$value", Modifier.width(32.dp), textAlign = TextAlign.End, style = MaterialTheme.typography.labelMedium)
    }
}

@Composable
fun ExploreScreen(vm: AppViewModel, onFilter: (FeedFilter) -> Unit) {
    val list by vm.reports.collectAsStateWithLifecycle()
    val stats by produceState<PublicStats?>(null, vm) { value = vm.stats() }
    val cities = stats?.cities?.map { it.name to it.n } ?: remember(list) { list.groupingBy { it.city }.eachCount().toList().sortedByDescending { it.second } }
    val types = stats?.categories?.map { it.name to it.n } ?: remember(list) { list.groupingBy { it.category }.eachCount().toList().sortedByDescending { it.second } }
    val offices = stats?.offices?.map { it.name to it.n } ?: remember(list) { list.mapNotNull { it.office }.groupingBy { it }.eachCount().toList().sortedByDescending { it.second } }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp)) {
        ScreenTitle(stringResource(R.string.explore_title))
        Text(stringResource(if (stats == null) R.string.stats_local else R.string.stats_public),
            style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(Space.m))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            StatCell(Modifier.weight(1f), "${stats?.total ?: list.size}", stringResource(R.string.stat_reports))
            StatCell(Modifier.weight(1f), "${stats?.verified ?: list.count { it.status != Status.InReview }}", stringResource(R.string.stat_verified))
            StatCell(Modifier.weight(1f), "${stats?.actionTaken ?: list.count { it.status == Status.ActionTaken }}", stringResource(R.string.stat_action))
        }
        if (cities.isEmpty()) {
            EmptyState(stringResource(R.string.empty_public), stringResource(R.string.review_wait))
            return@Column
        }
        SectionLabel(stringResource(R.string.explore_cities))
        cities.forEach { (n, v) -> BarRow(n, v, cities.first().second) { onFilter(FeedFilter(city = n)) } }
        SectionLabel(stringResource(R.string.explore_types))
        types.forEach { (n, v) -> BarRow(n, v, types.first().second) { onFilter(FeedFilter(type = n)) } }
        if (offices.isNotEmpty()) {
            SectionLabel(stringResource(R.string.explore_offices))
            offices.forEach { (n, v) -> BarRow(n, v, offices.first().second) { onFilter(FeedFilter(query = n)) } }
        }
    }
}

@Composable
fun AlertsScreen(vm: AppViewModel, onTrack: (Long) -> Unit) {
    val alerts by vm.alerts.collectAsStateWithLifecycle()
    val status by vm.sync.collectAsStateWithLifecycle()
    val loading = status.refreshing
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = Space.l)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            ScreenTitle(stringResource(R.string.tab_alerts))
            Spacer(Modifier.weight(1f))
            if (status.alertsIssue == null) {
                TextButton(onClick = vm::refresh, enabled = !loading) { Text(stringResource(R.string.refresh_data)) }
            }
        }
        if (loading) LinearProgressIndicator(Modifier.fillMaxWidth())
        SyncNotice(loading, status.alertsIssue, vm::refresh)
        if (alerts.isEmpty() && !loading && status.alertsIssue == null) {
            EmptyState(stringResource(R.string.alerts_empty), stringResource(R.string.alerts_hint))
        }
        alerts.forEach { a ->
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            val id = alertReceipt(a)
            if (id == null) Text(a, Modifier.fillMaxWidth().padding(vertical = Space.l))
            else Column(Modifier.fillMaxWidth().clickable { onTrack(id) }.padding(vertical = Space.m)) {
                Text(a)
                Text(stringResource(R.string.track_number, id), style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(top = Space.xs))
            }
        }
    }
}
