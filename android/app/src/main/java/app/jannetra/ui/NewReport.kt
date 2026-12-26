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
import androidx.compose.foundation.selection.toggleable
import androidx.compose.ui.semantics.Role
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
import androidx.compose.ui.layout.ContentScale
import coil3.compose.AsyncImage
import coil3.request.CachePolicy
import coil3.request.ImageRequest
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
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
@OptIn(FlowPreview::class, ExperimentalMaterial3Api::class)
@Composable
fun NewReportScreen(vm: AppViewModel, p: UserPrefs, onOpen: (Long) -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val category = vm.draftCategory
    val city = remember(p.home) { derivedStateOf { vm.draftCity.value ?: p.home } }
    // Keep an in-progress report tied to the original city if home changes in Settings.
    LaunchedEffect(p.home) {
        snapshotFlow { vm.draftBody.value.isNotBlank() || vm.draftOffice.value.isNotBlank() ||
            vm.draftAmount.value.isNotBlank() || vm.photoPath.value != null }.collect { started ->
            if (started && vm.draftCity.value == null) vm.draftCity.value = p.home
        }
    }
    val whenText = vm.draftWhen
    val body = vm.draftBody
    val office = vm.draftOffice
    val amount = vm.draftAmount
    val freshAlias = vm.freshAlias
    val allowComments = vm.allowComments
    val photoPath = vm.photoPath
    val photoHash = vm.photoHash
    val issue by vm.submissionIssue.collectAsStateWithLifecycle()
    var busy by remember { mutableStateOf(false) }
    val sending by vm.sending
    var photoError by remember { mutableStateOf(false) }
    var tooShort by remember { mutableStateOf(false) }
    var askVoice by remember { mutableStateOf(false) }
    var voiceMissing by remember { mutableStateOf(false) }
    var showSafe by rememberSaveable { mutableStateOf(true) }

    var review by remember { mutableStateOf<NewReport?>(null) }
    var editingPhoto by rememberSaveable { mutableStateOf(false) }
    var discard by remember { mutableStateOf(false) }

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

    issue?.let { problem ->
        AlertDialog(
            onDismissRequest = { vm.submissionIssue.value = null },
            title = { Text(stringResource(R.string.unconfirmed)) },
            text = { Text(problem.explanation() + "\n\n" + stringResource(R.string.unsent_draft)) },
            confirmButton = {
                TextButton(onClick = { vm.submissionIssue.value = null }) { Text(stringResource(R.string.edit_draft)) }
            }
        )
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
        ScreenTitle(stringResource(R.string.new_report))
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
        val catalog by vm.places.collectAsStateWithLifecycle()
        LaunchedEffect(Unit) { vm.loadPlaces() }
        Pick(R.string.lbl_kind, catalog?.categories ?: Categories, category)
        SectionLabel(stringResource(R.string.lbl_where))
        var newArea by remember { mutableStateOf<String?>(null) }
        val badAmount = wholeAmount(amount.value) == null
        fun changeArea(selected: String) {
            vm.draftCity.value = selected
            vm.draftCurrency.value = null
            amount.value = ""
            newArea = null
        }
        PlacePicker(vm, city.value) { selected ->
            if (selected != city.value) {
                if (amount.value.isEmpty()) changeArea(selected) else newArea = selected
            }
        }
        newArea?.let { selected ->
            AlertDialog(onDismissRequest = { newArea = null },
                title = { Text(stringResource(R.string.change_area)) },
                text = { Text(stringResource(R.string.area_change)) },
                confirmButton = {
                    TextButton(onClick = { changeArea(selected) }) { Text(stringResource(R.string.change_area)) }
                },
                dismissButton = { TextButton(onClick = { newArea = null }) { Text(stringResource(R.string.cancel)) } })
        }

        SectionLabel(stringResource(R.string.lbl_what))
        BodyField(body, tooShort) { tooShort = false }
        ContactTools(body.value) { body.value = it }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f)) { Counter(body) }
            TextButton(onClick = { askVoice = true }) { Text(stringResource(R.string.speak)) }
        }
        if (askVoice) AlertDialog(
            onDismissRequest = { askVoice = false },
            title = { Text(stringResource(R.string.speak)) },
            text = { Text(stringResource(R.string.voice_notice)) },
            dismissButton = { TextButton(onClick = { askVoice = false }) { Text(stringResource(R.string.cancel)) } },
            confirmButton = {
                TextButton(onClick = {
                    askVoice = false
                    voiceMissing = false
                    try {
                        vm.awaitingResult = true
                        speak.launch(Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                            .putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
                            .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM))
                    } catch (_: ActivityNotFoundException) {
                        vm.awaitingResult = false
                        voiceMissing = true
                    }
                }) { Text(stringResource(R.string.voice_start)) }
            },
        )
        if (tooShort) Hint(stringResource(R.string.err_short))
        if (voiceMissing) Hint(stringResource(R.string.voice_missing))
        DupHint(vm, city, category, body, onOpen)

        SectionLabel(stringResource(R.string.lbl_office))
        TextFieldBox(office, 80)
        ContactTools(office.value) { office.value = it }
        Pick(R.string.lbl_when, catalog?.whenOptions ?: WhenOptions, whenText)
        val international = city.value == NO_PLACE || regionCode(city.value) != null
        val codes = catalog?.currencies.orEmpty()
        val currency = vm.draftCurrency.value ?: remember(city.value, codes) { suggestedCurrency(city.value, codes) }
        SectionLabel(stringResource(if (international) R.string.global_amount else R.string.lbl_amount))
        if (international) {
            CurrencyPicker(codes, currency) { vm.draftCurrency.value = it }
            if (catalog == null) TextButton(onClick = vm::loadPlaces) { Text(stringResource(R.string.retry_places)) }
        }
        OutlinedTextField(
            value = amount.value,
            onValueChange = { input ->
                amount.value = wholeAmount(input) ?: input.take(32)
            },
            isError = badAmount,
            enabled = !international || currency != null,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )

        if (badAmount) Hint(stringResource(R.string.invalid_amount))
        if (international && currency == null && catalog != null) Hint(stringResource(R.string.select_currency))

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
            OutlinedButton(onClick = { editingPhoto = true }, enabled = !busy) {
                Text(stringResource(R.string.redact))
            }
            if (editingPhoto) MaskEditor(File(photoPath.value!!), onCancel = { editingPhoto = false }) { edited ->
                removePhoto()
                photoPath.value = edited.file.absolutePath
                photoHash.value = edited.sha256
                editingPhoto = false
            }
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
        if (tooShort) Hint(stringResource(R.string.err_short))
        Button(
            enabled = !sending && !busy && !badAmount,
            onClick = {
                val text = body.value.trim()
                if (text.length < 20) { tooShort = true; return@Button }
                review = NewReport(
                    alias = p.alias, freshAlias = freshAlias.value, city = city.value, category = category.value,
                    whenText = whenText.value, body = text, office = office.value.trim(),
                    amount = amountForReport(city.value, amount.value, currency) ?: return@Button,
                    photoPath = photoPath.value, evidenceHash = photoHash.value, commentsOpen = allowComments.value,
                )
            },
            modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
        ) { Text(stringResource(R.string.review_report)) }
        TextButton(onClick = { discard = true }, enabled = !busy, modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.discard_draft))
        }
        if (discard) AlertDialog(
            onDismissRequest = { discard = false },
            title = { Text(stringResource(R.string.discard_draft)) },
            text = { Text(stringResource(R.string.discard_note)) },
            confirmButton = { TextButton(onClick = {
                vm.discardDraft()
                discard = false
            }) { Text(stringResource(R.string.delete), color = MaterialTheme.colorScheme.error) } },
            dismissButton = { TextButton(onClick = { discard = false }) { Text(stringResource(R.string.cancel)) } },
        )
        review?.let { draft ->
            var checked by remember(draft) { mutableStateOf(false) }
            var previewReady by remember(draft) { mutableStateOf(draft.photoPath == null) }
            var previewFailed by remember(draft) { mutableStateOf(false) }
            ModalBottomSheet(onDismissRequest = { review = null },
                sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
                Column(Modifier.verticalScroll(rememberScrollState()).navigationBarsPadding().padding(Space.l),
                    verticalArrangement = Arrangement.spacedBy(Space.m)) {
                    Text(stringResource(R.string.review_report), style = MaterialTheme.typography.titleLarge)
                    Text(listOf(draft.city, draft.category, draft.whenText).joinToString("  ·  "),
                        style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                    Text(draft.body)
                    if (draft.office.isNotBlank()) Text(stringResource(R.string.office_is, draft.office))
                    if (draft.amount.isNotBlank()) Text(stringResource(R.string.amount_asked, displayAmount(draft.amount)))
                    draft.photoPath?.let {
                        val request = remember(it) {
                            ImageRequest.Builder(ctx).data(File(it)).memoryCachePolicy(CachePolicy.DISABLED)
                                .diskCachePolicy(CachePolicy.DISABLED).build()
                        }
                        AsyncImage(model = request, contentDescription = stringResource(R.string.lbl_photo),
                            onSuccess = { previewReady = true },
                            onError = { previewReady = false; previewFailed = true },
                            contentScale = ContentScale.Fit, modifier = Modifier.fillMaxWidth().heightIn(max = 260.dp))
                    }
                    HorizontalDivider()
                    Text(if (draft.freshAlias) stringResource(R.string.fresh_alias) else draft.alias,
                        style = MaterialTheme.typography.labelLarge)
                    if (PrivacyCheck.containsContact(draft.body) || PrivacyCheck.containsContact(draft.office)) {
                        Text(stringResource(R.string.possible_contact), color = MaterialTheme.colorScheme.error)
                    }
                    if (previewFailed) Hint(stringResource(R.string.photo_failed))
                    Text(stringResource(R.string.review_visibility), style = MaterialTheme.typography.titleMedium)
                    Text(stringResource(R.string.review_private), style = MaterialTheme.typography.bodyMedium)
                    Row(Modifier.fillMaxWidth().toggleable(checked, enabled = previewReady, role = Role.Checkbox,
                        onValueChange = { checked = it }).padding(vertical = Space.s),
                        verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked, onCheckedChange = null, enabled = previewReady)
                        Text(stringResource(R.string.review_checked), Modifier.weight(1f).padding(start = Space.m))
                    }
                    Button(enabled = checked && previewReady, onClick = {
                        review = null
                        vm.create(draft)
                    }, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.send_report)) }
                    TextButton(onClick = { review = null }, modifier = Modifier.fillMaxWidth()) {
                        Text(stringResource(R.string.edit_draft))
                    }
                }
            }
        }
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
    val remaining = (20 - body.value.trim().length).coerceAtLeast(0)
    Column {
        Text("${body.value.length} / 500", style = MaterialTheme.typography.labelSmall)
        Text(if (remaining == 0) stringResource(R.string.draft_ready) else stringResource(R.string.draft_minimum, remaining),
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun Hint(text: String) {
    Text(text, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
}

/** Looks for a similar report 400 ms after the person stops typing, off the main thread. */
@OptIn(FlowPreview::class, ExperimentalMaterial3Api::class)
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

/** Only the current editor holds the original. Edits or leaving the screen discard undo. */
@Composable
internal fun ContactTools(text: String, update: (String) -> Unit) {
    var original by remember { mutableStateOf<String?>(null) }
    val canUndo = original?.let { PrivacyCheck.maskContact(it) == text } == true
    LaunchedEffect(text) { if (!canUndo) original = null }
    if (canUndo) {
        TextButton(onClick = { original?.let(update); original = null }) {
            Text(stringResource(R.string.undo_text_mask))
        }
    } else if (remember(text) { PrivacyCheck.containsContact(text) }) {
        Text(stringResource(R.string.possible_contact), color = MaterialTheme.colorScheme.error,
            style = MaterialTheme.typography.bodySmall)
        TextButton(onClick = { original = text; update(PrivacyCheck.maskContact(text)) }) {
            Text(stringResource(R.string.mask_contact))
        }
    }
}
