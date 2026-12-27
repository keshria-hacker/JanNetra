package app.jannetra.ui

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.*
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.jannetra.R
import app.jannetra.data.*
import coil3.compose.AsyncImage
import coil3.request.CachePolicy
import coil3.request.ImageRequest
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

// ---------- small shared pieces ----------

@Composable
fun Status.label(): String = stringResource(
    when (this) {
        Status.InReview -> R.string.st_review
        Status.Verified -> R.string.st_verified
        Status.SentToAuthority -> R.string.st_sent
        Status.ActionTaken -> R.string.st_action
    }
)

@Composable
fun StatusMark(s: Status) {
    val c = if (s == Status.InReview) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.primary
    Box(Modifier.size(8.dp).background(c, if (s == Status.ActionTaken) RoundedCornerShape(50) else RoundedCornerShape(2.dp)))
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ChipGroup(options: List<String>, selected: String, onSelect: (String) -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(Space.s), verticalArrangement = Arrangement.spacedBy(Space.s)) {
        options.forEach { o -> FilterChip(selected = o == selected, onClick = { onSelect(o) }, label = { Text(optionLabel(o)) }) }
    }
}

@Composable
fun SectionLabel(text: String) {
    Text(
        text, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(top = Space.xl, bottom = Space.s),
    )
}

@Composable
fun Photo(r: Report, height: Dp) {
    var failed by remember(r.photoUrl) { mutableStateOf(false) }
    val url = r.photoUrl
    if (url == null || failed) {
        Text(stringResource(R.string.photo_note), style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(vertical = Space.s))
        return
    }
    val context = LocalContext.current
    val request = remember(context, url) {
        ImageRequest.Builder(context).data(url).diskCachePolicy(CachePolicy.DISABLED)
            .memoryCachePolicy(CachePolicy.DISABLED).build()
    }
    var loading by remember(request) { mutableStateOf(true) }
    Box(Modifier.fillMaxWidth().height(height).clip(MaterialTheme.shapes.medium)
        .background(MaterialTheme.colorScheme.surfaceVariant), contentAlignment = Alignment.Center) {
        if (loading) CircularProgressIndicator(Modifier.size(24.dp))
        AsyncImage(model = request, contentDescription = stringResource(R.string.lbl_photo),
            onSuccess = { loading = false }, onError = { failed = true },
            contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
    }
}

// ---------- feed ----------

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FeedScreen(vm: AppViewModel, track: () -> Unit, onResumeDraft: () -> Unit, onOpen: (Long) -> Unit) {
    val items by vm.feed.collectAsStateWithLifecycle()
    val prefs by vm.prefs.collectAsStateWithLifecycle()
    val hasMore by vm.hasMore.collectAsStateWithLifecycle()
    val f by vm.filter.collectAsStateWithLifecycle()
    val status by vm.sync.collectAsStateWithLifecycle()
    val loading = status.refreshing
    val listState = rememberLazyListState()
    var showFilters by rememberSaveable { mutableStateOf(false) }
    val cityChips = (listOf("All", "Following", f.city) + prefs?.follow.orEmpty()).distinct()
    var compact by rememberSaveable { mutableStateOf(false) }

    val activeFilters = f.count
    val paging by vm.loadingMore.collectAsStateWithLifecycle()
    val pageIssue by vm.pageIssue.collectAsStateWithLifecycle()
    // Filtered pages may have no matches. Let the reader choose how far to search.
    LaunchedEffect(listState, f, hasMore, pageIssue, loading) {
        if (f == FeedFilter() && hasMore && pageIssue == null && !loading) {
            snapshotFlow { listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0 }
                .collect { last -> if (last > 0 && last >= listState.layoutInfo.totalItemsCount - 3) vm.loadMore() }
        }
    }

    PullToRefreshBox(isRefreshing = loading, onRefresh = { vm.refresh() }, modifier = Modifier.fillMaxSize()) {
        LazyColumn(state = listState, contentPadding = PaddingValues(bottom = Space.xl)) {
            item(key = "start") {
                ReportHeader(vm.hasDraft, vm.sending.value, onResumeDraft, track)
            }
            item(key = "search", contentType = "search") {
                Row(Modifier.padding(horizontal = Space.l).fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.weight(1f)) { ScreenTitle(stringResource(R.string.public_feed)) }
                    if (f == FeedFilter() && items.isNotEmpty()) {
                        TextButton(onClick = { compact = !compact }) {
                            Text(stringResource(if (compact) R.string.entry_full else R.string.entry_compact))
                        }
                    }
                    if (f != FeedFilter()) TextButton(onClick = { vm.filter.value = FeedFilter() }) {
                        Text(stringResource(R.string.clear))
                    }
                }
                Row(Modifier.padding(start = Space.l, end = Space.xs, top = Space.xs), verticalAlignment = Alignment.CenterVertically) {
                    TextField(
                        value = f.query,
                        onValueChange = { q -> vm.filter.update { it.copy(query = q.take(100)) } },
                        placeholder = { Text(stringResource(R.string.search_hint)) },
                        leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                        trailingIcon = if (f.query.isEmpty()) null else {
                            { IconButton(onClick = { vm.filter.update { it.copy(query = "") } }) {
                                Icon(Icons.Filled.Close, stringResource(R.string.clear_search))
                            } }
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        colors = TextFieldDefaults.colors(
                            focusedContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                            unfocusedContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                            focusedIndicatorColor = Color.Transparent,
                            unfocusedIndicatorColor = Color.Transparent,
                        ),
                        modifier = Modifier.weight(1f),
                    )
                    TextButton(onClick = { showFilters = true }) {
                        Text(if (activeFilters == 0) stringResource(R.string.filters) else stringResource(R.string.filters_n, activeFilters))
                    }
                }
            }
            item(key = "cities", contentType = "chips") {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = Space.l, vertical = Space.s),
                    horizontalArrangement = Arrangement.spacedBy(Space.s),
                ) {
                    items(cityChips, key = { it }) { c ->
                        FilterChip(
                            selected = f.city == c,
                            onClick = { vm.filter.update { it.copy(city = c) } },
                            label = {
                                Text(
                                    when (c) {
                                        NO_PLACE -> stringResource(R.string.no_place)
                                        "All" -> stringResource(R.string.filter_all)
                                        "Following" -> stringResource(R.string.filter_following)
                                        else -> areaLabel(c)
                                    }
                                )
                            },
                        )
                    }
                    item(key = "place-picker") {
                        PlacePicker(vm, null) { place -> vm.filter.update { it.copy(city = place) } }
                    }
                }
            }
            if (loading || status.feedIssue != null) {
                item(key = "connection", contentType = "banner") {
                    Box(Modifier.padding(horizontal = Space.l)) {
                        SyncNotice(loading, status.feedIssue, vm::refresh)
                    }
                }
            }
            if (f != FeedFilter() && items.isNotEmpty()) {
                item(key = "matches") {
                    Text(stringResource(R.string.match_count, items.size), Modifier.padding(horizontal = Space.l, vertical = Space.s),
                        style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            if (items.isEmpty() && !loading && status.feedIssue == null) {
                item(key = "empty", contentType = "empty") {
                    if (f == FeedFilter()) EmptyState(stringResource(R.string.home_empty), stringResource(R.string.home_wait))
                    else {
                        EmptyState(stringResource(R.string.no_matches))
                        if (f == FeedFilter(query = f.query)) {
                            exactReceipt(f.query)?.let { id ->
                                key(id) { Box(Modifier.padding(horizontal = Space.l)) { LookupButton(id, vm, onOpen) } }
                            }
                        }
                    }
                }
            }
            items(items, key = { it.id }, contentType = { "report" }) { r ->
                ReportRow(
                    r = r, compact = compact,
                    saved = r.id.toString() in prefs?.saved.orEmpty(),
                    onSave = { vm.toggle(Keys.saved, r.id.toString()) },
                    onOpen = { onOpen(r.id) },
                    onConfirm = { vm.confirm(r.id) },
                    modifier = Modifier.animateItem(),
                )
            }
            if (hasMore && !loading) {
                item(key = "older") {
                    Column(Modifier.fillMaxWidth().padding(Space.l), horizontalAlignment = Alignment.CenterHorizontally) {
                        if (paging) LinearProgressIndicator(Modifier.fillMaxWidth())
                        else {
                            pageIssue?.let { Text(it.explanation(), color = MaterialTheme.colorScheme.error) }
                            OutlinedButton(onClick = vm::loadMore) {
                                Text(stringResource(if (pageIssue == null) R.string.older_reports else R.string.retry_feed))
                            }
                        }
                    }
                }
            }
        }
    }
    if (showFilters) {
        val places by vm.places.collectAsStateWithLifecycle()
        LaunchedEffect(Unit) { vm.loadPlaces() }
        FilterSheet(f, places?.categories ?: Categories, onChange = { g -> vm.filter.update { g(it) } }) { showFilters = false }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun FilterSheet(f: FeedFilter, categories: List<String>, onChange: ((FeedFilter) -> FeedFilter) -> Unit, onClose: () -> Unit) {
    val all = stringResource(R.string.type_all)
    ModalBottomSheet(onDismissRequest = onClose) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = Space.l).padding(bottom = Space.xl).navigationBarsPadding()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.filters), style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                TextButton(onClick = { onChange { FeedFilter(query = it.query, city = it.city) } }) { Text(stringResource(R.string.clear)) }
            }
            Spacer(Modifier.height(Space.s))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(Space.s)) {
                FilterChip(selected = !f.top, onClick = { onChange { it.copy(top = false) } }, label = { Text(stringResource(R.string.sort_latest)) })
                FilterChip(selected = f.top, onClick = { onChange { it.copy(top = true) } }, label = { Text(stringResource(R.string.sort_top)) })
            }
            Spacer(Modifier.height(Space.l))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(Space.s)) {
                FilterChip(f.savedOnly, { onChange { it.copy(savedOnly = !it.savedOnly) } }, { Text(stringResource(R.string.sec_saved)) })
                FilterChip(f.photosOnly, { onChange { it.copy(photosOnly = !it.photosOnly) } }, { Text(stringResource(R.string.has_photo)) })
            }
            SectionLabel(stringResource(R.string.report_status))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(Space.s)) {
                Status.entries.forEach { status ->
                    FilterChip(f.status == status, { onChange { it.copy(status = if (it.status == status) null else status) } },
                        { Text(status.label()) })
                }
            }
            SectionLabel(stringResource(R.string.report_category))
            ChipGroup(listOf(all) + categories, f.type ?: all) { c -> onChange { it.copy(type = if (c == all) null else c) } }
            Spacer(Modifier.height(Space.l))
            Button(onClick = onClose, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.done)) }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ReportRow(r: Report, compact: Boolean, saved: Boolean, onSave: () -> Unit, onOpen: () -> Unit, onConfirm: () -> Unit, modifier: Modifier = Modifier) {
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    Column(modifier.padding(horizontal = Space.l, vertical = 5.dp).fillMaxWidth()
        .clip(MaterialTheme.shapes.large).background(MaterialTheme.colorScheme.surface)) {
        Column(Modifier.fillMaxWidth().clickable(onClick = onOpen).padding(horizontal = Space.l, vertical = Space.m)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(areaLabel(r.city) + "  ·  " + optionLabel(r.category), style = MaterialTheme.typography.labelLarge,
                    modifier = Modifier.weight(1f), color = MaterialTheme.colorScheme.primary)
                Text("#" + r.id, style = MaterialTheme.typography.labelMedium, color = muted)
            }
            Spacer(Modifier.height(Space.s))
            if (compact) Text(r.title.ifBlank { r.body }, maxLines = 2, overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.titleMedium)
            else Narrative(r, preview = true)
            if (!compact && r.hasPhoto) {
                Spacer(Modifier.height(Space.m))
                Photo(r, 168.dp)
            }
            Spacer(Modifier.height(Space.m))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(Space.m), verticalArrangement = Arrangement.spacedBy(Space.xs)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    StatusMark(r.status)
                    Spacer(Modifier.width(6.dp))
                    Text(r.status.label(), style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                }
                Text(optionLabel(r.whenText), style = MaterialTheme.typography.labelMedium, color = muted)
                if (r.commentsOpen) Text(stringResource(R.string.n_comments, r.commentCount),
                    style = MaterialTheme.typography.labelMedium, color = muted)
            }
        }
        if (!compact) FlowRow(Modifier.padding(horizontal = Space.l).padding(bottom = Space.s),
            horizontalArrangement = Arrangement.spacedBy(Space.m)) {
            if (r.mine || r.confirmedByMe) {
                Text(stringResource(if (r.mine) R.string.your_report else R.string.you_confirmed, r.confirmations),
                    style = MaterialTheme.typography.labelLarge, color = muted, modifier = Modifier.padding(vertical = 14.dp))
            } else {
                OutlinedButton(onClick = onConfirm) { Text(stringResource(R.string.see_too, r.confirmations)) }
            }
            FilterChip(selected = saved, onClick = onSave, label = { Text(stringResource(if (saved) R.string.saved else R.string.save)) })
        }
    }
}

@Composable
private fun Narrative(report: Report, preview: Boolean) {
    // The server often derives its title from the first 90 characters of the narrative.
    val derived = report.body.startsWith(report.title)
    if (!derived) {
        Text(report.title, style = MaterialTheme.typography.titleLarge)
        Spacer(Modifier.height(Space.xs))
    }
    Text(report.body, style = if (derived && preview) MaterialTheme.typography.titleMedium else MaterialTheme.typography.bodyLarge,
        maxLines = if (preview) 4 else Int.MAX_VALUE, overflow = TextOverflow.Ellipsis)
}

// ---------- helpers ----------

fun copyText(ctx: Context, text: String) {
    val cm = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    val clip = ClipData.newPlainText("JanNetra", text)
    clip.description.extras = android.os.PersistableBundle().apply {
        putBoolean("android.content.extra.IS_SENSITIVE", true)
    }
    cm.setPrimaryClip(clip)
}

fun shareText(ctx: Context, text: String) {
    val i = Intent(Intent.ACTION_SEND).apply { type = "text/plain"; putExtra(Intent.EXTRA_TEXT, text) }
    ctx.startActivity(Intent.createChooser(i, null))
}

fun openUrl(ctx: Context, url: String) {
    try { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) } catch (_: ActivityNotFoundException) {}
}

fun rtiText(r: Report) = """
To,
The Public Information Officer,
${r.category} department, ${r.city}

Subject: Information under Section 6(1) of the Right to Information Act, 2005

I request the following information:
1. Action taken, if any, on complaints about: ${r.title}.
2. Names and designations of officials on duty at the place and time mentioned.
3. The fee schedule and receipt rules for this service.

Date: ____    Place: ${r.city}
Applicant: ____
""".trimIndent()

// ---------- detail sheet ----------

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun DetailSheet(id: Long, vm: AppViewModel, p: UserPrefs, say: (String) -> Unit, onClose: () -> Unit) {
    // Read the StateFlow directly: it has a value on the very first frame.
    val all by vm.reports.collectAsStateWithLifecycle()
    val flagged by vm.flagged.collectAsStateWithLifecycle()
    LaunchedEffect(id) { vm.loadComments(id) }
    val report = all.firstOrNull { it.id == id }
    if (report == null) { // it was deleted or hidden
        LaunchedEffect(Unit) { onClose() }
        return
    }
    val ctx = LocalContext.current
    val key = id.toString()
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    var posting by remember(id) { mutableStateOf(false) }
    var draft by remember(id) { mutableStateOf("") }
    val shareLine = "${report.title} (JanNetra)"
    val rtiMsg = stringResource(R.string.rti_copied)

    ModalBottomSheet(onDismissRequest = onClose, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        LazyColumn(Modifier.imePadding(), contentPadding = PaddingValues(start = Space.l, end = Space.l, bottom = Space.xl)) {
            item {
                ScreenTitle(stringResource(R.string.report_number, id))
                Text("${report.alias} · ${areaLabel(report.city)} · ${optionLabel(report.category)} · ${optionLabel(report.whenText)}", style = MaterialTheme.typography.labelMedium, color = muted)
                Spacer(Modifier.height(Space.s))
                Narrative(report, preview = false)
                if (report.hasPhoto) { Spacer(Modifier.height(Space.m)); Photo(report, 220.dp) }
                report.amount?.let { Text(stringResource(R.string.amount_asked, displayAmount(it)), color = muted, modifier = Modifier.padding(top = Space.s)) }
                report.office?.let { Text(stringResource(R.string.office_is, it), color = muted) }
                report.evidenceHash?.let {
                    Text(
                        stringResource(R.string.evidence_hash) + ": " + it.take(16) + "…",
                        style = MaterialTheme.typography.labelSmall, color = muted, modifier = Modifier.padding(top = Space.s),
                    )
                }
                Spacer(Modifier.height(Space.l))
                Text(stringResource(R.string.report_status), color = muted, style = MaterialTheme.typography.labelMedium)
                Row(Modifier.padding(vertical = Space.s), verticalAlignment = Alignment.CenterVertically) {
                    StatusMark(report.status)
                    Spacer(Modifier.width(Space.s))
                    Text(report.status.label(), style = MaterialTheme.typography.titleMedium)
                }
                report.officialResponse?.let {
                    Column(
                        Modifier.padding(top = Space.m).fillMaxWidth().clip(RoundedCornerShape(10.dp))
                            .background(MaterialTheme.colorScheme.primaryContainer).padding(Space.m)
                    ) {
                        Text(stringResource(R.string.official_response), style = MaterialTheme.typography.labelMedium, color = muted)
                        Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onPrimaryContainer)
                    }
                }
                Spacer(Modifier.height(Space.l))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(Space.s), verticalArrangement = Arrangement.spacedBy(Space.s)) {
                    FilterChip(
                        selected = key in p.saved,
                        onClick = { vm.toggle(Keys.saved, key) },
                        label = { Text(stringResource(if (key in p.saved) R.string.saved else R.string.save)) },
                    )
                    AssistChip(onClick = { shareText(ctx, shareLine) }, label = { Text(stringResource(R.string.share)) })
                    AssistChip(
                        onClick = { openUrl(ctx, "https://wa.me/?text=" + Uri.encode(shareLine)) },
                        label = { Text(stringResource(R.string.whatsapp)) },
                    )
                    if (!report.mine && !report.confirmedByMe) {
                        AssistChip(onClick = { vm.confirm(id) },
                            label = { Text(stringResource(R.string.see_too, report.confirmations)) })
                    }
                    if (report.city != NO_PLACE) FilterChip(
                        selected = report.city in p.follow,
                        onClick = { vm.toggle(Keys.follow, report.city) },
                        label = {
                            Text(stringResource(if (report.city in p.follow) R.string.following_city else R.string.follow_city, areaLabel(report.city)))
                        },
                    )
                    if (indianPlace(report.city)) AssistChip(onClick = { copyText(ctx, rtiText(report)); say(rtiMsg) }, label = { Text(stringResource(R.string.draft_rti)) })
                    AssistChip(
                        onClick = { vm.flag(id) },
                        enabled = id !in flagged,
                        label = { Text(stringResource(if (id in flagged) R.string.flagged else R.string.flag)) },
                    )
                }
                Spacer(Modifier.height(Space.xl))
                Text(stringResource(R.string.comments), style = MaterialTheme.typography.titleSmall)
                if (report.comments.isEmpty()) {
                    Text(stringResource(R.string.no_comments), color = muted, modifier = Modifier.padding(vertical = Space.s))
                }
            }
            items(report.comments) { c ->
                HorizontalDivider(Modifier.padding(top = 10.dp), color = MaterialTheme.colorScheme.outlineVariant)
                Text(c.alias, style = MaterialTheme.typography.labelMedium, color = muted, modifier = Modifier.padding(top = Space.s))
                Text(c.text, modifier = Modifier.padding(bottom = 2.dp))
            }
            item {
                Spacer(Modifier.height(Space.m))
                if (!report.commentsOpen) {
                    Text(stringResource(R.string.comments_off), color = muted)
                } else {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(
                            value = draft, enabled = !posting,
                            onValueChange = { if (it.length <= 300) draft = it },
                            placeholder = { Text(if (report.mine) stringResource(R.string.comment_as, report.alias) else stringResource(R.string.thread_reply)) },
                            singleLine = true,
                            modifier = Modifier.weight(1f),
                        )
                        TextButton(
                            onClick = {
                                posting = true
                                vm.comment(id, draft.trim()) { ok ->
                                    posting = false
                                    if (ok) draft = ""
                                }
                            },
                            enabled = !posting && draft.isNotBlank(),
                        ) { Text(stringResource(R.string.post)) }
                    }
                    if (!posting) ContactTools(draft) { draft = it }
                }
            }
        }
    }
}

@Composable
internal fun LookupButton(id: Long, vm: AppViewModel, onOpen: (Long) -> Unit) {
    val scope = rememberCoroutineScope()
    var busy by remember(id) { mutableStateOf(false) }
    var issue by remember(id) { mutableStateOf<RequestIssue?>(null) }
    Column {
        TextButton(enabled = !busy, onClick = {
            busy = true
            issue = null
            scope.launch {
                try {
                    issue = vm.loadReport(id)
                    if (issue == null) onOpen(id)
                } finally {
                    busy = false
                }
            }
        }) { Text(stringResource(R.string.lookup_report, id)) }
        if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
        issue?.let { Text(it.explanation(), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
    }
}
