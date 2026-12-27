package app.jannetra.ui

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.jannetra.R
import app.jannetra.updates.Update

@Composable
fun UpdateDialog(vm: AppViewModel, say: (String) -> Unit) {
    val updater = vm.updater
    val state by updater.status.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var requestingPermission by rememberSaveable { mutableStateOf(false) }
    fun install(ready: Update.Ready) {
        updater.dismiss()
        try {
            val source = FileProvider.getUriForFile(context, context.packageName + ".updates", ready.file)
            context.startActivity(Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(source, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            })
        } catch (_: RuntimeException) {
            say(context.getString(R.string.install_failed))
        }
    }
    val settings = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        requestingPermission = false
        val ready = updater.status.value as? Update.Ready ?: return@rememberLauncherForActivityResult
        if (context.packageManager.canRequestPackageInstalls()) install(ready)
        else {
            updater.dismiss()
            say(context.getString(R.string.install_failed))
        }
    }
    LaunchedEffect(state) {
        if (state !is Update.Ready) requestingPermission = false
    }
    when (val current = state) {
        Update.Idle -> Unit
        is Update.Ready -> LaunchedEffect(current) {
            if (requestingPermission) return@LaunchedEffect
            if (context.packageManager.canRequestPackageInstalls()) install(current)
            else try {
                requestingPermission = true
                vm.awaitingResult = true
                settings.launch(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:" + context.packageName)))
            } catch (_: RuntimeException) {
                requestingPermission = false
                vm.awaitingResult = false
                updater.dismiss()
                say(context.getString(R.string.install_failed))
            }
        }
        is Update.Offer -> AlertDialog(
            onDismissRequest = updater::dismiss,
            title = { Text(stringResource(R.string.update_title, current.tag)) },
            text = { Text(stringResource(R.string.update_explain)) },
            dismissButton = { TextButton(onClick = updater::dismiss) { Text(stringResource(R.string.update_later)) } },
            confirmButton = { Button(onClick = { updater.download(current.tag) }) { Text(stringResource(R.string.update_now)) } },
        )
        else -> AlertDialog(
            onDismissRequest = updater::dismiss,
            title = { Text(stringResource(R.string.updates)) },
            text = {
                when (current) {
                    is Update.Message -> Text(stringResource(current.text))
                    is Update.Download -> Column(verticalArrangement = Arrangement.spacedBy(Space.m)) {
                        Text(stringResource(R.string.download_percent, current.percent))
                        LinearProgressIndicator(progress = { current.percent / 100f }, modifier = Modifier.fillMaxWidth())
                    }
                    else -> LinearProgressIndicator(Modifier.fillMaxWidth())
                }
            },
            confirmButton = {
                TextButton(onClick = updater::dismiss) {
                    Text(stringResource(if (current is Update.Message) R.string.got_it else R.string.cancel))
                }
            },
        )
    }
}
