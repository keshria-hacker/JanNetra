package app.jannetra.ui

import java.io.File
import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Intent
import android.speech.RecognizerIntent
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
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

@OptIn(FlowPreview::class, ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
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
    var validation by remember { mutableStateOf<Int?>(null) }
    var askVoice by remember { mutableStateOf(false) }
    var voiceMissing by remember { mutableStateOf(false) }
    var stage by vm.draftStage
    val focus = LocalFocusManager.current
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
    val catalog by vm.places.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { vm.loadPlaces() }
    val codes = catalog?.currencies.orEmpty()
    val currency = vm.draftCurrency.value ?: remember(city.value, codes) { suggestedCurrency(city.value, codes) }
    val international = city.value == NO_PLACE || regionCode(city.value) != null
    val formattedAmount = amountForReport(city.value, amount.value, currency)
    val badAmount = formattedAmount == null
    val scroll = rememberScrollState()
    fun go(next: ReportStage) {
        focus.clearFocus()
        validation = null
        stage = next
        scope.launch { scroll.scrollTo(0) }
    }
    BackHandler(enabled = stage != ReportStage.Story && !editingPhoto) { go(stage.previous()) }
    Column(
        Modifier.fillMaxSize().imePadding().verticalScroll(scroll)
            .padding(horizontal = Space.l, vertical = Space.m)
    ) {
        StepHeading(stage) { go(stage.previous()) }
        Spacer(Modifier.height(Space.s))
        when (stage) {
            ReportStage.Story -> {
                Text(stringResource(R.string.safe_note), style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(Space.l))
                ReportChoice(R.string.field_topic, R.string.select_topic, catalog?.categories ?: Categories,
                    category.value) { category.value = it; validation = null }
                Spacer(Modifier.height(Space.s))
                ReportChoice(R.string.field_time, R.string.select_time, catalog?.whenOptions ?: WhenOptions,
                    whenText.value) { whenText.value = it; validation = null }
                Spacer(Modifier.height(Space.m))
                BodyField(body, validation == R.string.err_short) { validation = null }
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
                if (voiceMissing) Hint(stringResource(R.string.voice_missing))
                DupHint(vm, city, category, body, onOpen)
                Example()
                validation?.let {
                    Text(stringResource(it), Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                        color = MaterialTheme.colorScheme.error)
                }
                Button(onClick = {
                    validation = storyError(category.value, whenText.value, body.value)
                    if (validation == null) go(ReportStage.Details)
                }, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                    Text(stringResource(R.string.detail_next))
                }
            }
            ReportStage.Details -> {
                Text(stringResource(R.string.detail_hint), style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                SectionLabel(stringResource(R.string.field_area))
                var newArea by remember { mutableStateOf<String?>(null) }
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
                Spacer(Modifier.height(Space.m))
                TextFieldBox(office, 80)
                ContactTools(office.value) { office.value = it }
                Spacer(Modifier.height(Space.l))
                var addAmount by remember { mutableStateOf(false) }
                if (!addAmount && amount.value.isBlank()) {
                    OutlinedButton(onClick = { addAmount = true }) { Text(stringResource(R.string.field_money)) }
                } else {
                    if (international) {
                        CurrencyPicker(codes, currency) { vm.draftCurrency.value = it }
                        if (catalog == null) TextButton(onClick = vm::loadPlaces) { Text(stringResource(R.string.retry_places)) }
                    }
                    OutlinedTextField(
                        value = amount.value,
                        onValueChange = { input ->
                            amount.value = wholeAmount(input) ?: input.take(32)
                        },
                        label = { Text(stringResource(if (international) R.string.global_amount else R.string.lbl_amount)) },
                        isError = badAmount,
                        enabled = !international || currency != null,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )

                    if (badAmount) Hint(stringResource(R.string.invalid_amount))
                    if (international && currency == null && catalog != null) Hint(stringResource(R.string.select_currency))
                }
                SectionLabel(stringResource(R.string.field_photo))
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
                Spacer(Modifier.height(Space.l))
                Button(enabled = !busy && !badAmount,
                    onClick = { go(ReportStage.Review) },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                    Text(stringResource(R.string.review_report))
                }
            }
            ReportStage.Review -> {
                // Never persist the draft or a privacy confirmation to saved instance state.
                if (storyError(category.value, whenText.value, body.value) != null || formattedAmount == null) {
                    LaunchedEffect(Unit) { go(if (badAmount) ReportStage.Details else ReportStage.Story) }
                    return@Column
                }
                var audience by vm.audience
                val supported = catalog?.privateReports == true
                val ready = audience == Audience.Public || (audience == Audience.Reviewers && supported)
                val draft = NewReport(
                    alias = p.alias, freshAlias = freshAlias.value, city = city.value, category = category.value,
                    whenText = whenText.value, body = body.value.trim(), office = office.value.trim(),
                    amount = formattedAmount, photoPath = photoPath.value, evidenceHash = photoHash.value,
                    commentsOpen = allowComments.value, privateOnly = audience == Audience.Reviewers,
                )
                var checked by remember(draft, audience) { mutableStateOf(false) }
                var previewReady by remember(draft.photoPath) { mutableStateOf(draft.photoPath == null) }
                var previewFailed by remember(draft.photoPath) { mutableStateOf(false) }
                Surface(color = MaterialTheme.colorScheme.surface, shape = MaterialTheme.shapes.large) {
                    Column(Modifier.fillMaxWidth().padding(Space.l), verticalArrangement = Arrangement.spacedBy(Space.m)) {
                        Text(listOf(areaLabel(draft.city), optionLabel(draft.category), optionLabel(draft.whenText)).joinToString("  ·  "),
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
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(Space.s)) {
                            TextButton(onClick = { go(ReportStage.Story) }) {
                                Text(stringResource(R.string.review_edit_story))
                            }
                            TextButton(onClick = { go(ReportStage.Details) }) {
                                Text(stringResource(R.string.review_edit_details))
                            }
                        }
                    }
                }
                AudienceChoices(audience, supported) { audience = it }
                if (catalog == null) TextButton(onClick = vm::loadPlaces) { Text(stringResource(R.string.retry_places)) }
                if (audience == Audience.Public) {
                    SectionLabel(stringResource(R.string.check_choices))
                    SwitchRow(stringResource(R.string.fresh_alias), if (freshAlias.value)
                        stringResource(R.string.privacy_alias) else p.alias, freshAlias.value) { freshAlias.value = it }
                    SwitchRow(stringResource(R.string.allow_comments), stringResource(R.string.privacy_comments),
                        allowComments.value) { allowComments.value = it }
                }
                HorizontalDivider(Modifier.padding(vertical = Space.l))
                if (PrivacyCheck.containsContact(draft.body) || PrivacyCheck.containsContact(draft.office)) {
                    Text(stringResource(R.string.possible_contact), color = MaterialTheme.colorScheme.error)
                }
                if (previewFailed) Hint(stringResource(R.string.photo_failed))
                Text(stringResource(R.string.review_private), style = MaterialTheme.typography.bodyMedium)
                Row(Modifier.fillMaxWidth().toggleable(checked, enabled = ready && previewReady, role = Role.Checkbox,
                    onValueChange = { checked = it }).heightIn(min = 48.dp).padding(vertical = Space.s),
                    verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked, onCheckedChange = null, enabled = ready && previewReady)
                    Text(stringResource(R.string.review_checked), Modifier.weight(1f).padding(start = Space.m))
                }
                Button(enabled = ready && checked && previewReady, onClick = {
                    vm.create(draft)
                }, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text(stringResource(R.string.send_report)) }
            }
        }
        if (vm.hasDraft) TextButton(onClick = { discard = true }, enabled = !busy, modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.discard_draft))
        }
        if (discard) AlertDialog(
            onDismissRequest = { discard = false },
            title = { Text(stringResource(R.string.discard_draft)) },
            text = { Text(stringResource(R.string.discard_note)) },
            confirmButton = { TextButton(onClick = {
                vm.discardDraft()
                go(ReportStage.Story)
                discard = false
            }) { Text(stringResource(R.string.delete), color = MaterialTheme.colorScheme.error) } },
            dismissButton = { TextButton(onClick = { discard = false }) { Text(stringResource(R.string.cancel)) } },
        )
        Spacer(Modifier.height(Space.xl))
    }
}

@Composable
private fun BodyField(body: MutableState<String>, error: Boolean, onEdit: () -> Unit) {
    OutlinedTextField(
        value = body.value,
        onValueChange = { if (it.length <= 500) { body.value = it; onEdit() } },
        label = { Text(stringResource(R.string.lbl_what)) },
        placeholder = { Text(stringResource(R.string.hint_what)) },
        isError = error,
        minLines = 4,
        modifier = Modifier.fillMaxWidth(),
    )
}

@Composable
private fun TextFieldBox(state: MutableState<String>, max: Int) {
    OutlinedTextField(
        label = { Text(stringResource(R.string.lbl_office)) },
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
@OptIn(FlowPreview::class, ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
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
