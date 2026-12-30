package com.elishaazaria.sayboard.ui

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.util.Log
import android.widget.Toast
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.ClickableText
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.livedata.observeAsState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.MutableLiveData
import com.elishaazaria.sayboard.R
import com.elishaazaria.sayboard.SettingsActivity
import com.elishaazaria.sayboard.Tools
import com.elishaazaria.sayboard.data.InstalledModelReference
import com.elishaazaria.sayboard.data.ModelLink
import com.elishaazaria.sayboard.downloader.FileDownloader
import com.elishaazaria.sayboard.downloader.messages.CancelCurrent
import com.elishaazaria.sayboard.downloader.messages.CancelFinished
import com.elishaazaria.sayboard.downloader.messages.CancelPending
import com.elishaazaria.sayboard.downloader.messages.DownloadError
import com.elishaazaria.sayboard.downloader.messages.DownloadProgress
import com.elishaazaria.sayboard.downloader.messages.DownloadState
import com.elishaazaria.sayboard.downloader.messages.ModelInfo
import com.elishaazaria.sayboard.downloader.messages.State
import com.elishaazaria.sayboard.downloader.messages.Status
import com.elishaazaria.sayboard.downloader.messages.StatusQuery
import com.elishaazaria.sayboard.downloader.messages.UnzipProgress
import com.elishaazaria.sayboard.recognition.recognizers.providers.Providers
import com.elishaazaria.sayboard.sayboardPreferenceModel
import dev.patrickgold.jetpref.datastore.model.observeAsState
import org.burnoutcrew.reorderable.ReorderableItem
import org.burnoutcrew.reorderable.detectReorder
import org.burnoutcrew.reorderable.rememberReorderableLazyListState
import org.burnoutcrew.reorderable.reorderable
import org.greenrobot.eventbus.EventBus
import org.greenrobot.eventbus.Subscribe
import org.greenrobot.eventbus.ThreadMode

data class DownloadModelProgress(
    val info: ModelInfo, var state: State, var progress: Float
) {
    fun withProgress(newProgress: Float) = DownloadModelProgress(info, state, newProgress)
    fun withState(newState: State) = DownloadModelProgress(info, newState, progress)
}

class ModelsSettingsUi(private val activity: SettingsActivity) {
    private val prefs by sayboardPreferenceModel()

    private val modelsPendingDownloadLD = MutableLiveData<List<ModelInfo>>(mutableListOf())
    private val modelsPendingDownload = mutableListOf<ModelInfo>()
    private val currentDownloadingModel = MutableLiveData<DownloadModelProgress?>()
    private val recognizerSourceProviders = Providers(activity)

    fun onCreate() = reloadModels()

    private fun reloadModels() {
        Log.d(TAG, "Reloading Models")
        val currentModels = prefs.modelsOrder.get().toMutableList()
        val installedModels = recognizerSourceProviders.installedModels()
        currentModels.removeAll { it !in installedModels }
        for (model in installedModels) if (model !in currentModels) currentModels.add(model)
        prefs.modelsOrder.set(currentModels)
    }

    @Composable
    fun Content() {
        val modelsPendingDownload by modelsPendingDownloadLD.observeAsState(mutableListOf())
        val currentDownloadingModel by currentDownloadingModel.observeAsState()
        val modelOrder by prefs.modelsOrder.observeAsState()
        var modelOrderData by remember { mutableStateOf(modelOrder) }
        modelOrderData = modelOrder

        val state = rememberReorderableLazyListState(onMove = { from, to ->
            // 列表头两项固定是「正在下载卡」+「分隔线」，其后是 pending 队列
            val fromIndex = from.index - modelsPendingDownload.size - 2
            val toIndex = to.index - modelsPendingDownload.size - 2
            if (fromIndex < 0 || toIndex < 0) return@rememberReorderableLazyListState
            prefs.modelsOrder.set(modelOrderData.toMutableList().apply {
                add(toIndex, removeAt(fromIndex))
            })
        })

        LazyColumn(
            state = state.listState,
            contentPadding = PaddingValues(bottom = 96.dp),
            modifier = Modifier.fillMaxSize().reorderable(state)
        ) {
            item {
                currentDownloadingModel?.let { current ->
                    DownloadingCard(current) { EventBus.getDefault().post(CancelCurrent(current.info)) }
                }
            }
            items(items = modelsPendingDownload) { info ->
                PendingCard(info) { EventBus.getDefault().post(CancelPending(info)) }
            }
            item { Divider(modifier = Modifier.padding(vertical = 8.dp)) }
            items(modelOrderData, { it.path }) { item ->
                ReorderableItem(state, key = item.path, modifier = Modifier.fillMaxWidth()) { isDragging ->
                    ModelCard(
                        item = item,
                        isDragging = isDragging,
                        dragHandle = { Modifier.detectReorder(state) },
                        onDelete = { Tools.deleteModel(item, activity); reloadModels() },
                        onLongPress = { ModelParamsActivity.start(activity, item.path, item.name) }
                    )
                }
            }
        }
    }

    @Composable
    private fun DownloadingCard(current: DownloadModelProgress, onCancel: () -> Unit) {
        Card(modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp)) {
            Column(modifier = Modifier.padding(12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(current.info.locale.displayName, style = MaterialTheme.typography.titleMedium)
                        Text(
                            current.info.url,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1
                        )
                        val stateText = stringResource(
                            id = when (current.state) {
                                State.NONE -> R.string.models_download_state_unknown
                                State.QUEUED -> R.string.models_download_state_pending
                                State.DOWNLOAD_STARTED -> R.string.models_download_state_download_started
                                State.DOWNLOAD_FINISHED -> R.string.models_download_state_download_finished
                                State.UNZIP_STARTED -> R.string.models_download_state_unzip_started
                                State.UNZIP_FINISHED -> R.string.models_download_state_unzip_finished
                                State.FINISHED -> R.string.models_download_state_finished
                                State.ERROR -> R.string.models_download_state_error
                                State.CANCELED -> R.string.models_download_state_canceled
                            }
                        )
                        Text(
                            stringResource(id = R.string.models_download_state).format(stateText),
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                    IconButton(onClick = onCancel) { Icon(Icons.Default.Cancel, contentDescription = null) }
                }
                LinearProgressIndicator(
                    progress = current.progress,
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp)
                )
            }
        }
    }

    @Composable
    private fun PendingCard(info: ModelInfo, onCancel: () -> Unit) {
        Card(modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(12.dp)) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(info.locale.displayName, style = MaterialTheme.typography.titleMedium)
                    Text(
                        info.url, style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1
                    )
                    Text(
                        stringResource(id = R.string.models_pending_download_state),
                        style = MaterialTheme.typography.bodySmall
                    )
                }
                IconButton(onClick = onCancel) { Icon(Icons.Default.Cancel, contentDescription = null) }
            }
        }
    }

    @OptIn(ExperimentalFoundationApi::class)
    @Composable
    private fun ModelCard(
        item: InstalledModelReference,
        isDragging: Boolean,
        dragHandle: @Composable () -> Modifier,
        onDelete: () -> Unit,
        onLongPress: () -> Unit,
    ) {
        Card(
            elevation = CardDefaults.cardElevation(defaultElevation = if (isDragging) 12.dp else 1.dp),
            colors = CardDefaults.cardColors(
                containerColor = if (isDragging) MaterialTheme.colorScheme.primaryContainer
                else MaterialTheme.colorScheme.surface
            ),
            modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp)
                .combinedClickable(onClick = {}, onLongClick = onLongPress)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth().padding(start = 14.dp, top = 10.dp, bottom = 10.dp)
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = item.name ?: stringResource(id = R.string.models_model_display_name_null),
                        style = MaterialTheme.typography.titleMedium
                    )
                    Text(
                        text = item.path,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1
                    )
                    Text(
                        text = "长按设置参数",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                IconButton(onClick = onDelete) { Icon(Icons.Default.Delete, contentDescription = null) }
                Box(modifier = dragHandle()) {
                    IconButton(onClick = {}) { Icon(Icons.Default.Menu, contentDescription = null) }
                }
            }
        }
    }

    @Composable
    fun Fab() {
        val modelOrder by prefs.modelsOrder.observeAsState()
        var showDownloadDialog by remember { mutableStateOf(false) }
        var showImportDialog by remember { mutableStateOf(false) }

        Column(
            verticalArrangement = Arrangement.spacedBy(10.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            SmallFloatingActionButton(onClick = {
                showDownloadDialog = true
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    val permissionCheck = ContextCompat.checkSelfPermission(
                        activity.applicationContext, Manifest.permission.POST_NOTIFICATIONS
                    )
                    if (permissionCheck != PackageManager.PERMISSION_GRANTED) {
                        ActivityCompat.requestPermissions(
                            activity, arrayOf(Manifest.permission.POST_NOTIFICATIONS),
                            SettingsActivity.PERMISSION_REQUEST_POST_NOTIFICATIONS
                        )
                    }
                }
            }) { Icon(imageVector = Icons.Default.Download, contentDescription = null) }

            FloatingActionButton(onClick = { showImportDialog = true }) {
                Icon(imageVector = Icons.Default.Folder, contentDescription = null)
            }
        }

        if (showDownloadDialog) {
            AlertDialog(
                onDismissRequest = { showDownloadDialog = false },
                title = { Text(stringResource(id = R.string.models_download_dialog_title)) },
                text = {
                    LazyColumn(
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                            .heightIn(0.dp, (LocalConfiguration.current.screenHeightDp * 0.6).dp)
                    ) {
                        items(items = ModelLink.values().filter { ml ->
                            modelOrder.none { ml.filename == it.path.substringAfterLast('/') }
                        }) { ml ->
                            Card(modifier = Modifier.fillMaxWidth().clickable {
                                showDownloadDialog = false
                                FileDownloader.downloadModel(ml, activity)
                            }) {
                                Column(modifier = Modifier.padding(12.dp)) {
                                    Text(ml.locale.displayName, style = MaterialTheme.typography.titleSmall)
                                    Text(
                                        ml.link, style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2
                                    )
                                }
                            }
                        }
                    }
                },
                confirmButton = {
                    TextButton(onClick = { showDownloadDialog = false }) {
                        Text(stringResource(id = R.string.button_cancel))
                    }
                }
            )
        }

        if (showImportDialog) {
            AlertDialog(
                onDismissRequest = { showImportDialog = false },
                title = { Text(stringResource(id = R.string.models_import_dialog_title)) },
                text = {
                    val annotatedString = buildAnnotatedString {
                        withStyle(style = SpanStyle(color = MaterialTheme.colorScheme.onSurface)) {
                            append(stringResource(id = R.string.models_import_dialog_text_before_link))
                        }
                        pushStringAnnotation(
                            tag = "sherpa-models",
                            annotation = "https://github.com/k2-fsa/sherpa-onnx/releases/tag/asr-models"
                        )
                        withStyle(style = SpanStyle(color = MaterialTheme.colorScheme.primary)) {
                            append(stringResource(id = R.string.models_import_dialog_text_link))
                        }
                        pop()
                        withStyle(style = SpanStyle(color = MaterialTheme.colorScheme.onSurface)) {
                            append(stringResource(id = R.string.models_import_dialog_text_after_link))
                        }
                    }
                    ClickableText(
                        text = annotatedString,
                        style = MaterialTheme.typography.bodyMedium,
                        onClick = { offset ->
                            annotatedString.getStringAnnotations(
                                tag = "sherpa-models", start = offset, end = offset
                            ).firstOrNull()?.let {
                                activity.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(it.item)))
                            }
                        })
                },
                confirmButton = {
                    TextButton(onClick = { showImportDialog = false; activity.importModel() }) {
                        Text(stringResource(id = R.string.models_import_dialog_import))
                    }
                },
                dismissButton = {
                    TextButton(onClick = { showImportDialog = false }) {
                        Text(stringResource(id = R.string.button_cancel))
                    }
                }
            )
        }
    }

    private fun updateCurrentDownloading(info: ModelInfo): DownloadModelProgress {
        var currentModel = currentDownloadingModel.value
        if (currentModel == null) {
            currentModel = DownloadModelProgress(info, State.NONE, 0f)
        } else if (currentModel.info != info) {
            val newCurrent = modelsPendingDownload.find { it == currentModel!!.info }
            if (newCurrent == null) {
                currentModel = DownloadModelProgress(info, State.NONE, 0f)
            } else {
                modelsPendingDownload.remove(newCurrent)
                modelsPendingDownloadLD.postValue(modelsPendingDownload.toList())
                currentModel = DownloadModelProgress(newCurrent, State.NONE, 0f)
            }
        }
        currentDownloadingModel.postValue(currentModel)
        return currentModel
    }

    @Subscribe(threadMode = ThreadMode.BACKGROUND)
    fun onAddToDownload(info: ModelInfo) {
        if (modelsPendingDownload.contains(info)) return
        modelsPendingDownload.add(info)
        modelsPendingDownloadLD.postValue(modelsPendingDownload.toList())
    }

    @Subscribe(threadMode = ThreadMode.BACKGROUND)
    fun onState(state: DownloadState) {
        when (state.state) {
            State.QUEUED -> onAddToDownload(state.info)
            State.DOWNLOAD_STARTED, State.NONE -> {
                modelsPendingDownload.remove(state.info)
                modelsPendingDownloadLD.postValue(modelsPendingDownload.toList())
                currentDownloadingModel.postValue(
                    updateCurrentDownloading(state.info).withState(state.state)
                )
            }

            State.FINISHED -> {
                currentDownloadingModel.postValue(null)
                reloadModels()
            }

            else -> currentDownloadingModel.postValue(
                updateCurrentDownloading(state.info).withState(state.state)
            )
        }
    }

    @Subscribe(threadMode = ThreadMode.BACKGROUND)
    fun onStatus(status: Status) {
        if (status.current != null) {
            onState(DownloadState(status.current, status.state))
            when (status.state) {
                State.DOWNLOAD_STARTED -> onDownloadProgress(
                    DownloadProgress(status.current, status.downloadProgress)
                )

                State.UNZIP_STARTED -> onUnzipProgress(
                    UnzipProgress(status.current, status.unzipProgress)
                )

                else -> {}
            }
        } else {
            currentDownloadingModel.postValue(null)
        }
        modelsPendingDownload.clear()
        for (modelInfo in status.queued) onState(DownloadState(modelInfo, State.QUEUED))
    }

    @Subscribe(threadMode = ThreadMode.BACKGROUND)
    fun onDownloadProgress(progress: DownloadProgress) {
        currentDownloadingModel.postValue(
            updateCurrentDownloading(progress.info).withProgress(progress.progress)
        )
    }

    @Subscribe(threadMode = ThreadMode.BACKGROUND)
    fun onUnzipProgress(progress: UnzipProgress) {
        currentDownloadingModel.postValue(
            updateCurrentDownloading(progress.info).withProgress(progress.progress)
        )
    }

    @Subscribe(threadMode = ThreadMode.BACKGROUND)
    fun onCancelFinished(event: CancelFinished) {
        if (currentDownloadingModel.value?.info == event.info) currentDownloadingModel.postValue(null)
    }

    @Subscribe(threadMode = ThreadMode.MAIN)
    fun onDownloadError(error: DownloadError) {
        Toast.makeText(activity, error.message, Toast.LENGTH_SHORT).show()
    }

    fun onStart() {
        EventBus.getDefault().register(this)
        EventBus.getDefault().post(StatusQuery())
    }

    fun onStop() = EventBus.getDefault().unregister(this)

    fun onResume() {
        reloadModels()
        EventBus.getDefault().post(StatusQuery())
    }

    companion object {
        private const val TAG = "ModelsSettingUi"
    }
}
