package app.jannetra.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.saveable.rememberSaveable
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
import androidx.compose.ui.semantics.Role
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
        Text(label, textAlign = TextAlign.Center, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun BarRow(label: String, value: Int, max: Int, onClick: () -> Unit) {
    Column(Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onClick).padding(vertical = Space.m)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(label, Modifier.weight(1f).padding(end = Space.s))
            Text("$value", style = MaterialTheme.typography.titleMedium)
        }
        Spacer(Modifier.height(Space.s))
        Box(Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(4.dp)).background(MaterialTheme.colorScheme.surfaceVariant)) {
            Box(Modifier.fillMaxWidth((value.toFloat() / max.coerceAtLeast(1)).coerceIn(0f, 1f))
                .fillMaxHeight().background(MaterialTheme.colorScheme.primary))
        }
    }
}

private enum class Breakdown(val label: Int) {
    Area(R.string.explore_cities), Topic(R.string.explore_types), Office(R.string.explore_offices)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ExploreScreen(vm: AppViewModel, onFilter: (FeedFilter) -> Unit) {
    val list by vm.reports.collectAsStateWithLifecycle()
    val stats by produceState<PublicStats?>(null, vm) { value = vm.stats() }
    val cities = stats?.cities?.map { it.name to it.n } ?: remember(list) { list.groupingBy { it.city }.eachCount().toList().sortedByDescending { it.second } }
    val types = stats?.categories?.map { it.name to it.n } ?: remember(list) { list.groupingBy { it.category }.eachCount().toList().sortedByDescending { it.second } }
    val offices = stats?.offices?.map { it.name to it.n } ?: remember(list) { list.mapNotNull { it.office }.groupingBy { it }.eachCount().toList().sortedByDescending { it.second } }

    var selection by rememberSaveable { mutableStateOf(Breakdown.Area) }
    val groups = listOf(Breakdown.Area to cities, Breakdown.Topic to types, Breakdown.Office to offices)
        .filter { it.second.isNotEmpty() }
    val current = groups.firstOrNull { it.first == selection } ?: groups.firstOrNull()
    val rows = current?.second.orEmpty()
    val largest = rows.maxOfOrNull { it.second } ?: 1

    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(Space.l)) {
        item {
            ScreenTitle(stringResource(R.string.explore_title))
            Text(stringResource(if (stats == null) R.string.stats_local else R.string.stats_public),
                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(Space.m))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                StatCell(Modifier.weight(1f), "${stats?.total ?: list.size}", stringResource(R.string.stat_reports))
                StatCell(Modifier.weight(1f), "${stats?.verified ?: list.count { it.status != Status.InReview }}", stringResource(R.string.stat_verified))
                StatCell(Modifier.weight(1f), "${stats?.actionTaken ?: list.count { it.status == Status.ActionTaken }}", stringResource(R.string.stat_action))
            }
            if (current == null) {
                EmptyState(stringResource(R.string.empty_public), stringResource(R.string.review_wait))
            } else {
                FlowRow(Modifier.padding(vertical = Space.m), horizontalArrangement = Arrangement.spacedBy(Space.s)) {
                    groups.forEach { (group, _) ->
                        FilterChip(current.first == group, { selection = group }, { Text(stringResource(group.label)) })
                    }
                }
                Text(stringResource(R.string.stat_hint), style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        if (current != null) items(rows) { (name, count) ->
            val (label, filter) = when (current.first) {
                Breakdown.Area -> areaLabel(name) to FeedFilter(city = name)
                Breakdown.Topic -> optionLabel(name) to FeedFilter(type = name)
                Breakdown.Office -> name to FeedFilter(query = name)
            }
            BarRow(label, count, largest) { onFilter(filter) }
        }
    }
}
