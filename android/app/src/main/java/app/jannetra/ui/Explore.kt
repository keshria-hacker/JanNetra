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
    Row(base.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.width(112.dp), maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyMedium)
        Box(Modifier.weight(1f).height(8.dp).clip(RoundedCornerShape(4.dp)).background(MaterialTheme.colorScheme.surfaceVariant)) {
            Box(Modifier.fillMaxWidth(value.toFloat() / max.coerceAtLeast(1)).fillMaxHeight().background(MaterialTheme.colorScheme.primary))
        }
        Text("$value", Modifier.width(32.dp), textAlign = TextAlign.End, style = MaterialTheme.typography.labelMedium)
    }
}

@Composable
fun ExploreScreen(vm: AppViewModel, onCity: (String) -> Unit) {
    val list by vm.reports.collectAsStateWithLifecycle()
    val cities = remember(list) { list.groupingBy { it.city }.eachCount().toList().sortedByDescending { it.second } }
    val types = remember(list) { list.groupingBy { it.category }.eachCount().toList().sortedByDescending { it.second } }
    val offices = remember(list) { list.mapNotNull { it.office }.groupingBy { it }.eachCount().toList().sortedByDescending { it.second } }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            StatCell(Modifier.weight(1f), "${list.size}", stringResource(R.string.stat_reports))
            StatCell(Modifier.weight(1f), "${list.count { it.status != Status.InReview }}", stringResource(R.string.stat_verified))
            StatCell(Modifier.weight(1f), "${list.count { it.status == Status.ActionTaken }}", stringResource(R.string.stat_action))
        }
        SectionLabel(stringResource(R.string.explore_cities))
        cities.forEach { (n, v) -> BarRow(n, v, cities.first().second) { onCity(n) } }
        SectionLabel(stringResource(R.string.explore_types))
        types.forEach { (n, v) -> BarRow(n, v, types.first().second) }
        if (offices.isNotEmpty()) {
            SectionLabel(stringResource(R.string.explore_offices))
            offices.forEach { (n, v) -> BarRow(n, v, offices.first().second) }
        }
    }
}

@Composable
fun AlertsScreen(vm: AppViewModel) {
    val alerts by vm.alerts.collectAsStateWithLifecycle()
    if (alerts.isEmpty()) {
        Text(stringResource(R.string.alerts_empty), color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(40.dp))
        return
    }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        alerts.forEach { a ->
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Text(a, Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surface).padding(16.dp))
        }
    }
}
