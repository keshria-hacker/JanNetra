package app.jannetra.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import app.jannetra.R

internal enum class Audience { Reviewers, Public }

@Composable
internal fun AudienceChoices(choice: Audience?, supported: Boolean, choose: (Audience) -> Unit) {
    Column(Modifier.selectableGroup().padding(top = Space.l)) {
        Text(stringResource(R.string.audience_title), style = MaterialTheme.typography.titleMedium)
        Audience.entries.forEach { option ->
            val privateOnly = option == Audience.Reviewers
            val enabled = !privateOnly || supported
            val selected = choice == option
            Row(Modifier.fillMaxWidth().selectable(selected, enabled, Role.RadioButton) { choose(option) }
                .heightIn(min = 48.dp).padding(vertical = Space.m), verticalAlignment = Alignment.Top) {
                RadioButton(selected, onClick = null, enabled = enabled)
                Column(Modifier.weight(1f).padding(start = Space.m)) {
                    Text(stringResource(if (privateOnly) R.string.reviewers_only else R.string.allow_publish),
                        style = MaterialTheme.typography.titleSmall)
                    Text(stringResource(when {
                        !enabled -> R.string.private_unavailable
                        privateOnly -> R.string.reviewers_explain
                        else -> R.string.review_visibility
                    }), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            if (privateOnly) HorizontalDivider()
        }
    }
}
