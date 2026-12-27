package app.jannetra.ui

import android.content.res.Resources
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.jannetra.R
import app.jannetra.data.NO_PLACE
import app.jannetra.data.localRegion

internal enum class ReportStage(val title: Int) {
    Story(R.string.write_step), Details(R.string.detail_step), Review(R.string.review_step);

    fun previous() = entries[(ordinal - 1).coerceAtLeast(0)]
}

internal fun storyError(topic: String, time: String, text: String): Int? = when {
    topic.isBlank() -> R.string.missing_topic
    time.isBlank() -> R.string.missing_time
    text.trim().length !in 20..500 -> R.string.err_short
    else -> null
}

@Composable
internal fun areaLabel(value: String): String =
    if (value == NO_PLACE) stringResource(R.string.no_place)
    else localRegion(value, LocalConfiguration.current.locales[0])

@Composable
internal fun optionLabel(value: String): String {
    return optionId(value)?.let { stringResource(it) } ?: value
}

private fun optionId(value: String): Int? = when (value) {
    "Police" -> R.string.choice_police
    "Traffic" -> R.string.choice_traffic
    "Ration (PDS)" -> R.string.choice_ration
    "Government office" -> R.string.choice_office
    "Hospital" -> R.string.choice_hospital
    "School" -> R.string.choice_school
    "Procurement" -> R.string.choice_procurement
    "Public works" -> R.string.choice_works
    "Courts" -> R.string.choice_courts
    "Elections" -> R.string.choice_elections
    "Licensing" -> R.string.choice_licensing
    "Other" -> R.string.choice_other
    "Just now" -> R.string.choice_now
    "Today" -> R.string.choice_today
    "This week" -> R.string.choice_week
    "This month" -> R.string.choice_month
    "Earlier" -> R.string.choice_earlier
    "Not sure" -> R.string.choice_unknown
    else -> null
}

// Resolve only public area and topic labels. Cache repeats for one search, including on long feeds.
internal fun searchLabels(resources: Resources): (String) -> String {
    val locale = resources.configuration.locales[0]
    val labels = mutableMapOf<String, String>()
    return { value ->
        labels.getOrPut(value) {
            if (value == NO_PLACE) resources.getString(R.string.no_place)
            else optionId(value)?.let { resources.getString(it) } ?: localRegion(value, locale)
        }
    }
}

@Composable
internal fun StepHeading(stage: ReportStage, onBack: () -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        if (stage != ReportStage.Story) TextButton(onClick = onBack) {
            Icon(Icons.AutoMirrored.Filled.ArrowBack, null)
            Text(stringResource(R.string.back_action))
        } else Text(stringResource(R.string.home_write), style = MaterialTheme.typography.labelLarge)
        Spacer(Modifier.weight(1f))
        Text(stringResource(R.string.step_of, stage.ordinal + 1, ReportStage.entries.size),
            style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
    }
    Row(Modifier.fillMaxWidth().padding(vertical = Space.m), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
        ReportStage.entries.forEach {
            HorizontalDivider(Modifier.weight(1f), thickness = 3.dp,
                color = if (it <= stage) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant)
        }
    }
    Text(stringResource(stage.title), Modifier.semantics { heading() }, style = MaterialTheme.typography.headlineMedium)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ReportChoice(label: Int, prompt: Int, choices: List<String>, value: String, choose: (String) -> Unit) {
    var open by remember { mutableStateOf(false) }
    OutlinedButton(onClick = { open = true }, modifier = Modifier.fillMaxWidth().heightIn(min = 54.dp),
        shape = MaterialTheme.shapes.medium, contentPadding = PaddingValues(horizontal = Space.m, vertical = Space.s)) {
        Column(Modifier.weight(1f)) {
            if (value.isNotEmpty()) Text(stringResource(label), style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(if (value.isBlank()) stringResource(prompt) else optionLabel(value),
                color = MaterialTheme.colorScheme.onSurface, style = MaterialTheme.typography.bodyLarge)
        }
        Icon(Icons.Filled.KeyboardArrowDown, null)
    }
    if (open) {
        ModalBottomSheet(onDismissRequest = { open = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
            Column(Modifier.verticalScroll(rememberScrollState()).navigationBarsPadding().padding(horizontal = Space.l)) {
                ScreenTitle(stringResource(prompt))
                choices.forEach { choice ->
                    Row(Modifier.fillMaxWidth().selectable(selected = value == choice, role = Role.RadioButton) {
                        choose(choice)
                        open = false
                    }.heightIn(min = 52.dp).padding(vertical = Space.s), verticalAlignment = Alignment.CenterVertically) {
                        Text(optionLabel(choice), Modifier.weight(1f))
                        if (choice == value) Icon(Icons.Filled.Check, null, tint = MaterialTheme.colorScheme.primary)
                    }
                    HorizontalDivider()
                }
            }
        }
    }
}
