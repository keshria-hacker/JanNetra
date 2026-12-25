package app.jannetra.ui

import java.io.File
import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Intent
import android.speech.RecognizerIntent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import app.jannetra.R
import app.jannetra.data.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Typing speed matters here. The text lives in a MutableState that only the small composables below read,
 * so each keystroke redraws the text box and the counter, not the whole form.
 */
@OptIn(FlowPreview::class)
@Composable
fun NewReportScreen(vm: AppViewModel, p: UserPrefs, onOpen: (Long) -> Unit, onSent: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val category = rememberSaveable { mutableStateOf(Categories[0]) }
    val city = rememberSaveable { mutableStateOf(p.home) }
    val whenText = rememberSaveable { mutableStateOf(WhenOptions[0]) }
    val body = vm.draftBody
    val office = vm.draftOffice
    val amount = vm.draftAmount
    val freshAlias = rememberSaveable { mutableStateOf(true) }
    val allowComments = rememberSaveable { mutableStateOf(false) }
    val photoPath = rememberSaveable { mutableStateOf<String?>(null) }
    val photoHash = rememberSaveable { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    val sending by vm.sending
    var photoError by remember { mutableStateOf(false) }
    var tooShort by remember { mutableStateOf(false) }
    var voiceMissing by remember { mutableStateOf(false) }
    var showSafe by rememberSaveable { mutableStateOf(true) }

    fun removePhoto() {
        val previous = photoPath.value
        photoPath.value = null
        photoHash.value = null
        if (previous != null) scope.launch(Dispatchers.IO) { File(previous).delete() }
    }

    val pick = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) scope.launch {
            busy = true
            val c = withContext(Dispatchers.IO) { PhotoCleaner.clean(ctx, uri) }
            if (c != null) {
                removePhoto()
                photoPath.value = c.file.absolutePath
                photoHash.value = c.sha256
            }
            photoError = c == null
            busy = false
        }
    }
    val speak = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { res ->
        if (res.resultCode == Activity.RESULT_OK) {
            val said = res.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()
            if (said != null) body.value = (body.value + " " + said).trim().take(500)
        }
    }

    if (sending) {
        Column(Modifier.fillMaxSize().padding(Space.l)) {
            LinearProgressIndicator(Modifier.fillMaxWidth())
            Text(stringResource(R.string.sending), Modifier.padding(top = Space.m))
        }
        return
    }
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).imePadding()
            .padding(horizontal = Space.l, vertical = Space.s)
    ) {
        if (showSafe) {
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(MaterialTheme.colorScheme.primaryContainer).padding(start = Space.m),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    stringResource(R.string.safe_note), Modifier.weight(1f),
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onPrimaryContainer,
                )
                TextButton(onClick = { showSafe = false }) { Text(stringResource(R.string.got_it)) }
            }
        }
        Pick(R.string.lbl_kind, Categories, category)
        Pick(R.string.lbl_where, Cities, city)

        SectionLabel(stringResource(R.string.lbl_what))
        BodyField(body, tooShort) { tooShort = false }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Counter(body)
            Spacer(Modifier.weight(1f))
            TextButton(onClick = {
                try {
                    vm.awaitingResult = true
                    speak.launch(
                        Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                            .putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
                            .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                    )
                } catch (_: ActivityNotFoundException) { voiceMissing = true }
            }) { Text(stringResource(R.string.speak)) }
        }
        if (tooShort) Hint(stringResource(R.string.err_short))
        if (voiceMissing) Hint(stringResource(R.string.voice_missing))
        DupHint(vm, city, category, body, onOpen)

        SectionLabel(stringResource(R.string.lbl_office))
        TextFieldBox(office, 80)
        Pick(R.string.lbl_when, WhenOptions, whenText)
        SectionLabel(stringResource(R.string.lbl_amount))
        OutlinedTextField(
            value = amount.value,
            onValueChange = { amount.value = it.filter(Char::isDigit).take(9) },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )

        SectionLabel(stringResource(R.string.lbl_photo))
        OutlinedButton(
            onClick = {
                vm.awaitingResult = true
                pick.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
            },
            enabled = !busy && !sending,
        ) { Text(if (busy) stringResource(R.string.preparing_photo) else stringResource(R.string.add_photo)) }
        if (photoPath.value != null) {
            Text(
                stringResource(R.string.photo_ready), color = MaterialTheme.colorScheme.primary,
                style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 6.dp),
            )
            TextButton(onClick = { removePhoto() }, enabled = !sending && !busy) {
                Text(stringResource(R.string.remove_photo))
            }
        }
        if (photoError) Hint(stringResource(R.string.photo_failed))

        Row(Modifier.fillMaxWidth().padding(top = Space.l), verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.allow_comments), Modifier.weight(1f))
            Switch(checked = allowComments.value, onCheckedChange = { allowComments.value = it })
        }
        SectionLabel(stringResource(R.string.lbl_postas))
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(if (freshAlias.value) stringResource(R.string.fresh_alias) else p.alias, Modifier.weight(1f))
            Switch(checked = freshAlias.value, onCheckedChange = { freshAlias.value = it })
        }
        Text(stringResource(R.string.public_note), style = MaterialTheme.typography.bodySmall,
            modifier = Modifier.padding(vertical = Space.m))
        Button(
            enabled = !sending && !busy,
            onClick = {
                val text = body.value.trim()
                if (text.length < 20) { tooShort = true; return@Button }
                vm.create(
                    NewReport(
                        alias = p.alias, freshAlias = freshAlias.value, city = city.value, category = category.value, whenText = whenText.value,
                        body = text, office = office.value.trim(), amount = amount.value,
                        photoPath = photoPath.value, evidenceHash = photoHash.value, commentsOpen = allowComments.value,
                    )
                ) { ok ->
                    if (ok) {
                        body.value = ""; office.value = ""; amount.value = ""; photoPath.value = null; photoHash.value = null
                        freshAlias.value = true
                        allowComments.value = false
                        onSent()
                    }
                }
            },
            modifier = Modifier.fillMaxWidth().height(52.dp),
        ) { Text(if (sending) stringResource(R.string.sending) else stringResource(R.string.send_report)) }
        Spacer(Modifier.height(Space.xl))
    }
}

@Composable
private fun Pick(label: Int, options: List<String>, state: MutableState<String>) {
    SectionLabel(stringResource(label))
    ChipGroup(options, state.value) { state.value = it }
}

@Composable
private fun BodyField(body: MutableState<String>, error: Boolean, onEdit: () -> Unit) {
    OutlinedTextField(
        value = body.value,
        onValueChange = { if (it.length <= 500) { body.value = it; onEdit() } },
        placeholder = { Text(stringResource(R.string.hint_what)) },
        isError = error,
        minLines = 4,
        modifier = Modifier.fillMaxWidth(),
    )
}

@Composable
private fun TextFieldBox(state: MutableState<String>, max: Int) {
    OutlinedTextField(
        value = state.value, onValueChange = { state.value = it.take(max) },
        singleLine = true, modifier = Modifier.fillMaxWidth(),
    )
}

@Composable
private fun Counter(body: MutableState<String>) {
    Text("${body.value.length} / 500", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
private fun Hint(text: String) {
    Text(text, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
}

/** Looks for a similar report 400 ms after the person stops typing, off the main thread. */
@OptIn(FlowPreview::class)
@Composable
private fun DupHint(
    vm: AppViewModel, city: State<String>, category: State<String>, body: State<String>, onOpen: (Long) -> Unit,
) {
    val dup by produceState<Report?>(null, city.value, category.value) {
        snapshotFlow { body.value }
            .debounce(400)
            .map { vm.similar(city.value, category.value, it) }
            .flowOn(Dispatchers.Default)
            .collect { value = it }
    }
    val d = dup ?: return
    Column(
        Modifier.padding(top = Space.s).fillMaxWidth().clip(RoundedCornerShape(10.dp))
            .background(MaterialTheme.colorScheme.surface).padding(Space.m)
    ) {
        Text(stringResource(R.string.similar_found, d.title), style = MaterialTheme.typography.bodySmall)
        TextButton(onClick = { onOpen(d.id) }) { Text(stringResource(R.string.open_it)) }
    }
}
