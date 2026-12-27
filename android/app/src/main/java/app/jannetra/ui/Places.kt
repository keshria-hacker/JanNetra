package app.jannetra.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.jannetra.R
import app.jannetra.data.*
import java.util.Currency

@Composable
internal fun PlacePicker(vm: AppViewModel, place: String?, choose: (String) -> Unit) {
    var open by remember { mutableStateOf(false) }
    val catalog by vm.places.collectAsStateWithLifecycle()
    val locale = LocalConfiguration.current.locales[0]
    val withheld = stringResource(R.string.no_place)
    val openPicker = { open = true; vm.loadPlaces() }
    if (place == null) FilterChip(false, openPicker, { Text(stringResource(R.string.choose_place)) })
    else OutlinedButton(onClick = openPicker, modifier = Modifier.fillMaxWidth()) {
        Text(when (place) {
            NO_PLACE -> withheld
            else -> localRegion(place, locale)
        })
    }
    if (open) {
        val options = remember(catalog, locale, withheld) {
            val local = Cities.filter { it != NO_PLACE }.map { it to "$it · India" }
            val countries = catalog?.regions.orEmpty().map { it to localRegion(it, locale) }.sortedBy { it.second }
            listOf(NO_PLACE to withheld) + local + countries
        }
        val loading by vm.loadingPlaces.collectAsStateWithLifecycle()
        ChoiceSheet(stringResource(R.string.choose_place), options, { open = false }, choose) {
            Text(stringResource(R.string.place_privacy), style = MaterialTheme.typography.bodySmall)
            if (loading) LinearProgressIndicator(Modifier.fillMaxWidth())
            else if (catalog == null) {
                Text(stringResource(R.string.places_unavailable), style = MaterialTheme.typography.bodySmall)
                TextButton(onClick = vm::loadPlaces) { Text(stringResource(R.string.retry_feed)) }
            }
        }
    }
}

@Composable
internal fun CurrencyPicker(codes: List<String>, code: String?, choose: (String) -> Unit) {
    var open by remember { mutableStateOf(false) }
    val locale = LocalConfiguration.current.locales[0]
    val label = stringResource(R.string.currency)
    OutlinedButton(onClick = { open = true }, enabled = codes.isNotEmpty()) {
        Text(if (code == null) label else "$label · $code")
    }
    if (open) {
        val options = remember(codes, locale) {
            codes.map { id ->
                val name = runCatching { Currency.getInstance(id).getDisplayName(locale) }.getOrDefault(id)
                id to "$id · $name"
            }
        }
        ChoiceSheet(label, options, { open = false }, choose) {}
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ChoiceSheet(
    title: String, options: List<Pair<String, String>>, close: () -> Unit,
    choose: (String) -> Unit, detail: @Composable () -> Unit,
) {
    var query by remember { mutableStateOf("") }
    val matches = remember(options, query) {
        val key = searchKey(query)
        options.filter { (raw, label) -> searchKey(raw).contains(key) || searchKey(label).contains(key) }
            .sortedByDescending { (raw, _) -> key.isNotEmpty() && (regionCode(raw) ?: raw).equals(key, true) }
    }
    ModalBottomSheet(onDismissRequest = close, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.fillMaxWidth().imePadding().navigationBarsPadding().padding(horizontal = Space.l)) {
            OutlinedTextField(query, { query = it.take(70) }, label = { Text(title) },
                singleLine = true, modifier = Modifier.fillMaxWidth())
            LazyColumn(Modifier.fillMaxWidth().heightIn(max = 460.dp)) {
                item { Column(Modifier.padding(vertical = Space.m)) { detail() } }
                if (matches.isEmpty()) item { Text(stringResource(R.string.no_places)) }
                items(matches, key = { it.first }) { (raw, label) ->
                    Text(label, Modifier.fillMaxWidth().clickable { choose(raw); close() }.padding(vertical = Space.l),
                        style = MaterialTheme.typography.bodyLarge)
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                }
            }
        }
    }
}
