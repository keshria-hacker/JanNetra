package app.jannetra.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.jannetra.BuildConfig
import app.jannetra.R
import app.jannetra.data.NO_PLACE
import app.jannetra.data.UserPrefs

@Composable
internal fun Guidance(icon: ImageVector, title: Int, text: Int) {
    Row(Modifier.fillMaxWidth().padding(vertical = Space.m).semantics(mergeDescendants = true) {}) {
        Icon(icon, null, tint = MaterialTheme.colorScheme.primary)
        Spacer(Modifier.width(Space.m))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Space.xs)) {
            Text(stringResource(title), style = MaterialTheme.typography.titleMedium)
            Text(stringResource(text), style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
internal fun Example() {
    var open by remember { mutableStateOf(false) }
    TextButton(onClick = { open = !open }) {
        Text(stringResource(if (open) R.string.show_less else R.string.example_title))
        Icon(if (open) Icons.Filled.KeyboardArrowUp else Icons.Filled.KeyboardArrowDown, null)
    }
    if (open) {
        Surface(shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.surfaceVariant) {
            Column(Modifier.padding(Space.l), verticalArrangement = Arrangement.spacedBy(Space.s)) {
                Text(stringResource(R.string.example_text))
                Text(stringResource(R.string.example_help), style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun GuideSheet(close: () -> Unit, write: () -> Unit, track: () -> Unit) {
    ModalBottomSheet(onDismissRequest = close, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.verticalScroll(rememberScrollState()).navigationBarsPadding()
            .padding(horizontal = Space.xl).padding(bottom = Space.l)) {
            ScreenTitle(stringResource(R.string.guide_title))
            Text(stringResource(R.string.guide_intro), style = MaterialTheme.typography.bodyMedium)
            Guidance(Icons.Filled.Edit, R.string.guide_write, R.string.guide_write_text)
            Example()
            HorizontalDivider()
            Guidance(Icons.Filled.Lock, R.string.guide_review, R.string.guide_review_text)
            HorizontalDivider()
            Guidance(Icons.Filled.Notifications, R.string.guide_track, R.string.guide_track_text)
            HorizontalDivider()
            Guidance(Icons.Filled.Info, R.string.guide_privacy, R.string.hide_hint)
            Button(onClick = write, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                Text(stringResource(R.string.tab_report))
            }
            TextButton(onClick = track, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.my_reports)) }
        }
    }
}

@Composable
internal fun Onboarding(p: UserPrefs, vm: AppViewModel) {
    var customize by rememberSaveable { mutableStateOf(false) }
    var city by rememberSaveable { mutableStateOf(NO_PLACE) }
    BackHandler(customize) { customize = false }
    Box(Modifier.fillMaxSize().safeDrawingPadding(), contentAlignment = Alignment.TopCenter) {
        Column(Modifier.widthIn(max = 520.dp).fillMaxSize().verticalScroll(rememberScrollState())
            .padding(Space.xl)) {
            Wordmark()
            if (customize) {
                Spacer(Modifier.height(Space.xl))
                ScreenTitle(stringResource(R.string.home_city))
                Text(stringResource(R.string.onb_city_sub), style = MaterialTheme.typography.bodyMedium)
                Spacer(Modifier.height(Space.m))
                PlacePicker(vm, city) { city = it }
                SectionLabel(stringResource(R.string.you_alias))
                Text(p.alias, style = MaterialTheme.typography.titleLarge)
                Text(stringResource(R.string.alias_note), style = MaterialTheme.typography.bodyMedium)
                TextButton(onClick = vm::rerollAlias) { Text(stringResource(R.string.new_name)) }
                Text(stringResource(R.string.welcome_later), style = MaterialTheme.typography.bodySmall)
            } else {
                CivicArt(Modifier.padding(top = 28.dp, bottom = Space.xl).fillMaxWidth(),
                    inverted = MaterialTheme.colorScheme.background.luminance() < .5f)
                Text(stringResource(R.string.welcome_title), Modifier.semantics { heading() },
                    style = MaterialTheme.typography.headlineLarge)
                Spacer(Modifier.height(Space.m))
                Text(stringResource(R.string.welcome_sub))
                HorizontalDivider(Modifier.padding(top = Space.xl))
                Guidance(Icons.Filled.Lock, R.string.welcome_privacy, R.string.welcome_risk)
            }
            if (BuildConfig.CLOUD_TEST) TestNotice()
            Spacer(Modifier.height(Space.xl))
            Button(onClick = { vm.finishOnboarding(city) }, modifier = Modifier.fillMaxWidth().heightIn(min = 54.dp)) {
                Text(stringResource(R.string.start))
            }
            TextButton(onClick = { customize = !customize }, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(if (customize) R.string.back_action else R.string.welcome_settings))
            }
        }
    }
}

@Composable
internal fun TestNotice() {
    Surface(color = MaterialTheme.colorScheme.tertiaryContainer,
        contentColor = MaterialTheme.colorScheme.onTertiaryContainer) {
        Text(stringResource(R.string.cloud_warning), style = MaterialTheme.typography.bodySmall,
            modifier = Modifier.fillMaxWidth().padding(horizontal = Space.l, vertical = 6.dp))
    }
}
