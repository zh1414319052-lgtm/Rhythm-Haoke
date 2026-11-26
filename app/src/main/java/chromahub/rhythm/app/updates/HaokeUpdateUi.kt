/* SPDX-License-Identifier: GPL-3.0-or-later */
package chromahub.rhythm.app.updates

import android.content.ContextWrapper
import android.content.Intent
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.viewmodel.compose.viewModel
import chromahub.rhythm.app.BuildConfig
import chromahub.rhythm.app.R
import chromahub.rhythm.app.shared.data.model.AppSettings
import kotlinx.coroutines.delay

@Composable private fun activityForUpdates(): ComponentActivity {
    var context=LocalContext.current
    while(context is ContextWrapper && context !is ComponentActivity) context=context.baseContext
    return context as ComponentActivity
}

@Composable private fun updater(): HaokeUpdateViewModel = viewModel(viewModelStoreOwner = activityForUpdates())

/** Register competing home overlays without tying their state to the updater. */
@Composable fun HaokeUpdateBusy(active: Boolean) {
    if(!BuildConfig.HAOKE_EDITION) return
    val model=updater(); val token=remember { Any() }
    DisposableEffect(active) {
        if(active) model.busy(token,true)
        onDispose { model.busy(token,false) }
    }
}

@Composable fun HaokeUpdateHost(autoEligible: Boolean,settings: AppSettings,
    autoSafety: ()->Boolean={true}) {
    if(!BuildConfig.HAOKE_EDITION) return
    val model=updater()
    val lifecycle=activityForUpdates().lifecycle
    var resumed by remember { mutableStateOf(lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) }
    DisposableEffect(lifecycle) {
        val observer=LifecycleEventObserver { _,_ -> resumed=lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED) }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer); model.automaticEligibility(false) }
    }
    val enabled by settings.updatesEnabled.collectAsState()
    val automatic by settings.autoCheckForUpdates.collectAsState()
    val offline by settings.offlineMode.collectAsState()
    val window=LocalWindowInfo.current
    val focused=window.isWindowFocused
    val busy=model.busyCount>0
    SideEffect {
        model.automaticGuard {
            lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED) && model.busyCount == 0 &&
                (window.isWindowFocused || model.ui.value.offer != null) &&
                autoSafety() && settings.updatesEnabled.value &&
                settings.autoCheckForUpdates.value && !settings.offlineMode.value
        }
    }
    LaunchedEffect(autoEligible,resumed,focused,busy,enabled,automatic,offline) {
        // The update's own Dialog loses host-window focus; preserve a visible offer.
        val ownDialog=model.ui.value.offer!=null
        val safe=autoEligible && resumed && !busy && (focused || ownDialog) && enabled && automatic && !offline
        if (!safe) model.automaticEligibility(false)
        else if (ownDialog) model.automaticEligibility(true)
        else {
            model.automaticEligibility(false)
            delay(650)
            model.automaticEligibility(true)
        }
    }
    val ui by model.ui.collectAsState()
    val offer=ui.offer
    if(offer!=null) HaokeReleaseDialog(offer,ui,model::dismiss,model::ignore,model::later)
}

/** Stateless rendering surface, also used for isolated native presentation checks. */
@androidx.annotation.Keep
@Composable fun HaokeReleaseDialog(offer: HaokeOffer,ui: HaokeUpdateUi,onDismiss: ()->Unit,onIgnore: ()->Unit,onLater: ()->Unit) {
    val context=LocalContext.current
    val notes=if(LocalConfiguration.current.locales[0].language=="zh") offer.release.zh else offer.release.en
    AlertDialog(
        onDismissRequest={ if(!ui.saving) onDismiss() },
        title={ Text(stringResource(R.string.haoke_update_available,offer.release.name)) },
        text={ Column(Modifier.verticalScroll(rememberScrollState())) {
            Text(notes)
            Spacer(Modifier.height(12.dp))
            Text(stringResource(R.string.haoke_update_browser_hint),style=MaterialTheme.typography.bodySmall)
            if(ui.status==HaokeCheckStatus.FAILED) Text(stringResource(R.string.haoke_update_failed),color=MaterialTheme.colorScheme.error)
        } },
        confirmButton={ TextButton(enabled=!ui.saving,onClick={
            runCatching { context.startActivity(Intent(Intent.ACTION_VIEW,offer.release.pageUrl.toUri())) }
                .onSuccess { onDismiss() }
                .onFailure { Toast.makeText(context,R.string.haoke_update_failed,Toast.LENGTH_SHORT).show() }
        }) { Text(stringResource(R.string.haoke_update_view)) } },
        dismissButton={ Column {
            TextButton(enabled=!ui.saving,onClick=onIgnore) { Text(stringResource(R.string.haoke_update_ignore)) }
            TextButton(enabled=!ui.saving,onClick=onLater) { Text(stringResource(R.string.haoke_update_later)) }
        } }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable fun HaokeUpdatesScreen(onBack: () -> Unit) {
    val model=updater(); val ui by model.ui.collectAsState()
    val screenLifecycle = LocalLifecycleOwner.current.lifecycle
    val activityLifecycle = activityForUpdates().lifecycle
    var canCheck by remember(screenLifecycle, activityLifecycle) { mutableStateOf(false) }
    DisposableEffect(model, screenLifecycle, activityLifecycle) {
        val token = Any()
        fun isResumed() = screenLifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED) &&
            activityLifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)
        val observer = LifecycleEventObserver { _, _ ->
            canCheck = isResumed()
            model.manualEligibility(token, if (canCheck) ::isResumed else null)
        }
        screenLifecycle.addObserver(observer)
        if (activityLifecycle !== screenLifecycle) activityLifecycle.addObserver(observer)
        onDispose {
            screenLifecycle.removeObserver(observer)
            if (activityLifecycle !== screenLifecycle) activityLifecycle.removeObserver(observer)
            model.manualEligibility(token, null)
        }
    }
    val context=LocalContext.current
    val settings=remember { AppSettings.getInstance(context) }
    val enabled by settings.updatesEnabled.collectAsState()
    val automatic by settings.autoCheckForUpdates.collectAsState()
    Scaffold(topBar={ TopAppBar(title={ Text(stringResource(R.string.haoke_update_title)) },
        navigationIcon={ TextButton(onClick=onBack) { Text(stringResource(R.string.haoke_update_back)) } }) }) { padding ->
        Column(Modifier.padding(padding).verticalScroll(rememberScrollState()).padding(20.dp),verticalArrangement=Arrangement.spacedBy(18.dp)) {
            Text(BuildConfig.VERSION_NAME,style=MaterialTheme.typography.headlineSmall)
            Text(stringResource(R.string.haoke_update_edition))
            Button(onClick=model::check,enabled=canCheck && ui.status!=HaokeCheckStatus.CHECKING && !ui.saving) {
                Text(stringResource(if(ui.status==HaokeCheckStatus.CHECKING) R.string.haoke_update_checking else R.string.haoke_update_check))
            }
            when(ui.status) {
                HaokeCheckStatus.CURRENT -> Text(stringResource(R.string.haoke_update_current))
                HaokeCheckStatus.INCOMPATIBLE -> Text(stringResource(R.string.haoke_update_incompatible))
                HaokeCheckStatus.FAILED -> Text(stringResource(R.string.haoke_update_failed),color=MaterialTheme.colorScheme.error)
                else -> Unit
            }
            Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween) {
                Text(stringResource(R.string.haoke_update_automatic),Modifier.weight(1f))
                Switch(checked=enabled && automatic,onCheckedChange={
                    settings.setUpdatesEnabled(it); settings.setAutoCheckForUpdates(it)
                })
            }
            Text(stringResource(R.string.haoke_update_privacy),style=MaterialTheme.typography.bodyMedium)
            TextButton(onClick={
                runCatching { context.startActivity(Intent(Intent.ACTION_VIEW,HaokeIdentity.detailPage.toUri())) }
                    .onFailure { Toast.makeText(context,R.string.haoke_update_failed,Toast.LENGTH_SHORT).show() }
            }) { Text(stringResource(R.string.haoke_update_website)) }
            Text(stringResource(R.string.haoke_update_attribution),style=MaterialTheme.typography.bodySmall)
        }
    }
}
