package app.jannetra.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.jannetra.R

@Composable
fun Wordmark(showName: Boolean = true) {
    val ink = MaterialTheme.colorScheme.onBackground
    val accent = MaterialTheme.colorScheme.primary
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
        Canvas(Modifier.size(34.dp, 26.dp)) {
            val w = size.width
            val h = size.height
            val eye = Path().apply {
                moveTo(w * .05f, h / 2)
                cubicTo(w * .32f, -h * .06f, w * .68f, -h * .06f, w * .95f, h / 2)
                cubicTo(w * .68f, h * 1.06f, w * .32f, h * 1.06f, w * .05f, h / 2)
                close()
            }
            drawPath(eye, ink, style = Stroke(2.dp.toPx()))
            drawCircle(accent, h * .29f)
            drawCircle(ink, h * .15f)
        }
        if (showName) Text(stringResource(R.string.app_name), fontSize = 23.sp, fontWeight = FontWeight.Bold,
            letterSpacing = (-1).sp, color = ink)
    }
}

@Composable
fun ScreenTitle(title: String) {
    Text(title, style = MaterialTheme.typography.headlineMedium,
        modifier = Modifier.semantics { heading() }.padding(top = Space.s, bottom = Space.m))
}

@Composable
fun EmptyState(title: String, hint: String = "") {
    Column(Modifier.fillMaxWidth().padding(horizontal = Space.xl, vertical = 36.dp),
        verticalArrangement = Arrangement.spacedBy(Space.s)) {
        HorizontalDivider(Modifier.width(36.dp), thickness = 3.dp, color = MaterialTheme.colorScheme.primary)
        Text(title, style = MaterialTheme.typography.titleLarge)
        if (hint.isNotBlank()) Text(hint, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
