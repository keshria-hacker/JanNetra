package app.jannetra.ui

import android.graphics.BitmapFactory
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import app.jannetra.R
import app.jannetra.data.CleanPhoto
import app.jannetra.data.Mask
import app.jannetra.data.PhotoCleaner
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

@Composable
fun MaskEditor(file: File, onCancel: () -> Unit, onApply: (CleanPhoto) -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var failed by remember { mutableStateOf(false) }
    var saving by remember { mutableStateOf(false) }
    var coords by rememberSaveable { mutableStateOf(floatArrayOf()) }
    val boxes = remember(coords) {
        coords.toList().chunked(4).map { (l, t, r, b) -> Mask(l, t, r, b) }
    }
    var drag by remember { mutableStateOf<Mask?>(null) }
    val preview by produceState<androidx.compose.ui.graphics.ImageBitmap?>(null, file) {
        value = withContext(Dispatchers.IO) { BitmapFactory.decodeFile(file.path)?.asImageBitmap() }
        failed = value == null
    }
    Dialog(onDismissRequest = {}, properties = DialogProperties(usePlatformDefaultWidth = false, securePolicy = androidx.compose.ui.window.SecureFlagPolicy.SecureOn)) {
        Surface(Modifier.fillMaxSize()) {
            Column(Modifier.systemBarsPadding().padding(Space.l).verticalScroll(rememberScrollState()),
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(Space.m)) {
                Text(stringResource(R.string.redact), style = MaterialTheme.typography.titleLarge)
                Text(stringResource(R.string.redact_hint), style = MaterialTheme.typography.bodyMedium)
                preview?.let { bitmap ->
                    val ratio = bitmap.width.toFloat() / bitmap.height
                    Box(Modifier.widthIn(max = 420.dp * ratio).fillMaxWidth().aspectRatio(ratio)) {
                        Image(bitmap, stringResource(R.string.lbl_photo), Modifier.fillMaxSize(), contentScale = ContentScale.FillBounds)
                        Canvas(Modifier.matchParentSize().pointerInput(saving) {
                            if (saving) return@pointerInput
                            var start = Offset.Zero
                            detectDragGestures(
                                onDragStart = { start = it },
                                onDragCancel = { drag = null },
                                onDragEnd = {
                                    drag?.let { coords += floatArrayOf(it.left, it.top, it.right, it.bottom) }
                                    drag = null
                                },
                            ) { change, _ ->
                                change.consume()
                                drag = Mask.fromDrag(start.x / size.width, start.y / size.height,
                                    change.position.x / size.width, change.position.y / size.height)
                            }
                        }) {
                            (boxes + listOfNotNull(drag)).forEach { m ->
                                drawRect(Color.Black, Offset(size.width * m.left, size.height * m.top),
                                    Size(size.width * (m.right - m.left), size.height * (m.bottom - m.top)))
                            }
                        }
                    }
                }
                if (failed) Text(stringResource(R.string.redact_failed), color = MaterialTheme.colorScheme.error)
                if (saving || (preview == null && !failed)) LinearProgressIndicator(Modifier.fillMaxWidth())
                Button(enabled = !saving && preview != null && boxes.isNotEmpty(), onClick = {
                    saving = true
                    scope.launch {
                        val edited = withContext(Dispatchers.IO) { PhotoCleaner.redact(ctx, file, boxes) }
                        if (edited != null) onApply(edited) else failed = true
                        saving = false
                    }
                }, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.apply_masks)) }
                TextButton(onClick = { coords = coords.copyOf(coords.size - 4) }, enabled = !saving && boxes.isNotEmpty()) {
                    Text(stringResource(R.string.undo_mask))
                }
                TextButton(enabled = !saving, onClick = onCancel) { Text(stringResource(R.string.cancel_masks)) }
            }
        }
    }
}
