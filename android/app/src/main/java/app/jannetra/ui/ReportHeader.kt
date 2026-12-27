package app.jannetra.ui

import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.jannetra.R

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ReportHeader(hasDraft: Boolean, writing: Boolean, write: () -> Unit, track: () -> Unit) {
    Surface(
        color = Color(0xFF16453E), contentColor = Color.White, shape = MaterialTheme.shapes.large,
        modifier = Modifier.fillMaxWidth().padding(horizontal = Space.l, vertical = Space.m),
    ) {
        Column(Modifier.padding(Space.l)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1.25f), verticalArrangement = Arrangement.spacedBy(Space.xs)) {
                    Text(stringResource(if (hasDraft) R.string.home_draft else R.string.home_title),
                        style = MaterialTheme.typography.titleLarge)
                    Text(stringResource(if (hasDraft) R.string.home_draft_note else R.string.home_intro),
                        style = MaterialTheme.typography.bodySmall, color = Color(0xFFD6E7DB))
                }
                if (androidx.compose.ui.platform.LocalDensity.current.fontScale < 1.4f) {
                    CivicArt(Modifier.weight(1f), inverted = true)
                }
            }
            Spacer(Modifier.height(Space.m))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(Space.s),
                verticalArrangement = Arrangement.spacedBy(Space.xs),
                modifier = Modifier.fillMaxWidth()) {
                Button(onClick = write, enabled = !writing,
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFFFF8E9), contentColor = Color(0xFF163D35)),
                    contentPadding = PaddingValues(horizontal = Space.l, vertical = Space.m),
                    modifier = Modifier.heightIn(min = 48.dp)) {
                    Icon(Icons.Filled.Edit, null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(Space.s))
                    Text(stringResource(if (hasDraft) R.string.home_continue else R.string.home_write))
                }
                TextButton(onClick = track, colors = ButtonDefaults.textButtonColors(contentColor = Color.White),
                    modifier = Modifier.heightIn(min = 48.dp)) { Text(stringResource(R.string.my_reports)) }
            }
        }
    }
}
