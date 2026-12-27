package app.jannetra.ui

import android.net.Uri
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.jannetra.BuildConfig
import app.jannetra.R
import app.jannetra.data.RequestIssue
import kotlinx.coroutines.delay
import java.text.DateFormat
import java.util.Date

@Composable
internal fun RequestIssue.explanation() = stringResource(when (this) {
    RequestIssue.Unavailable -> R.string.not_public
    RequestIssue.Network -> R.string.connection_network
    RequestIssue.Timeout -> R.string.connection_timeout
    RequestIssue.SecureConnection -> R.string.connection_secure
    RequestIssue.Busy -> R.string.connection_limit
    RequestIssue.Service -> R.string.connection_service
    RequestIssue.Access -> R.string.connection_access
    RequestIssue.Rejected -> R.string.connection_rejected
    RequestIssue.Incompatible -> R.string.connection_response
    RequestIssue.Photo -> R.string.connection_photo
})

@Composable
internal fun SyncNotice(refreshing: Boolean, issue: RequestIssue?, refresh: () -> Unit) {
    var slow by remember(refreshing) { mutableStateOf(false) }
    LaunchedEffect(refreshing) {
        if (refreshing && BuildConfig.CLOUD_TEST) {
            delay(4000)
            slow = true
        }
    }
    val notice = when {
        slow -> stringResource(R.string.connection_waking)
        !refreshing && issue != null -> issue.explanation()
        else -> return
    }
    Surface(
        color = if (slow) MaterialTheme.colorScheme.surfaceVariant else MaterialTheme.colorScheme.errorContainer,
        modifier = Modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite },
        shape = MaterialTheme.shapes.medium,
    ) {
        Column(Modifier.padding(Space.m)) {
            Text(notice, style = MaterialTheme.typography.bodyMedium)
            if (!refreshing) TextButton(onClick = refresh) { Text(stringResource(R.string.retry_feed)) }
        }
    }
}

@Composable
internal fun ConnectionDetails(vm: AppViewModel) {
    val status by vm.sync.collectAsStateWithLifecycle()
    val host = remember { Uri.parse(BuildConfig.API_BASE_URL).host }
    if (host == null) {
        Text(stringResource(R.string.sample_mode), style = MaterialTheme.typography.bodyMedium)
        return
    }
    val issue = status.feedIssue ?: status.alertsIssue
    val label = when {
        status.refreshing -> R.string.connection_checking
        status.feedIssue != null && status.alertsIssue != null -> R.string.connection_failed
        status.feedIssue != null -> R.string.connection_feed
        status.alertsIssue != null -> R.string.connection_alerts
        status.lastSuccessMs != null -> R.string.connection_ok
        else -> R.string.connection_unchecked
    }
    SectionLabel(stringResource(R.string.connection_title))
    Surface(shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surface) {
        Column(Modifier.fillMaxWidth().padding(Space.l), verticalArrangement = Arrangement.spacedBy(Space.s)) {
            Text(host, style = MaterialTheme.typography.titleMedium)
            Text(stringResource(label), style = MaterialTheme.typography.bodyMedium)
            status.lastSuccessMs?.let {
                val time = DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT).format(Date(it))
                Text(stringResource(R.string.connection_last, time), style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (status.refreshing) LinearProgressIndicator(Modifier.fillMaxWidth())
            if (status.refreshing || issue != null) {
                SyncNotice(status.refreshing, issue, vm::refresh)
            } else {
                OutlinedButton(onClick = vm::refresh) { Text(stringResource(R.string.connection_check)) }
            }
        }
    }
}

@Composable
internal fun SessionRecovery(vm: AppViewModel) {
    var confirm by remember { mutableStateOf(false) }
    val status by vm.sync.collectAsStateWithLifecycle()
    val withdrawing by vm.withdrawing.collectAsStateWithLifecycle()
    val ready = !status.refreshing && !vm.sending.value && !withdrawing
    Column(
        Modifier.fillMaxSize().systemBarsPadding().verticalScroll(rememberScrollState()).padding(Space.xl),
        verticalArrangement = Arrangement.spacedBy(Space.l),
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Wordmark()
            Spacer(Modifier.weight(1f))
            TextButton(onClick = { vm.covered.value = true }) { Text(stringResource(R.string.hide)) }
        }
        ScreenTitle(stringResource(R.string.session_unavailable))
        Text(stringResource(R.string.session_explanation))
        Button(onClick = vm::retrySession, enabled = ready, modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.retry_feed))
        }
        TextButton(onClick = { confirm = true }, enabled = ready, modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.new_account))
        }
    }
    if (confirm) {
        AlertDialog(
            onDismissRequest = { confirm = false },
            title = { Text(stringResource(R.string.new_account)) },
            text = { Text(stringResource(R.string.new_account_warning)) },
            confirmButton = {
                TextButton(enabled = ready, onClick = { confirm = false; vm.abandonExpiredSession() }) {
                    Text(stringResource(R.string.new_account), color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = { TextButton(onClick = { confirm = false }) { Text(stringResource(R.string.cancel)) } },
        )
    }
}
