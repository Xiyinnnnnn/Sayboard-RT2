package com.elishaazaria.sayboard

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Keyboard
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.livedata.observeAsState
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.app.ActivityCompat
import androidx.lifecycle.MutableLiveData
import com.elishaazaria.sayboard.downloader.FileDownloader
import com.elishaazaria.sayboard.theme.SayboardM3Theme
import androidx.core.view.WindowCompat
import com.elishaazaria.sayboard.ui.m3.M3SystemBars
import com.elishaazaria.sayboard.ui.GrantPermissionUi
import com.elishaazaria.sayboard.ui.KeyboardSettingsUi
import com.elishaazaria.sayboard.ui.LogicSettingsUi
import com.elishaazaria.sayboard.ui.ModelsSettingsUi
import com.elishaazaria.sayboard.ui.UISettingsUi

class SettingsActivity : ComponentActivity() {

    private val micGranted = MutableLiveData<Boolean>(true)
    private val imeGranted = MutableLiveData<Boolean>(true)

    private val modelSettingsUi = ModelsSettingsUi(this)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Tools.createNotificationChannel(this)

        checkPermissions()

        modelSettingsUi.onCreate()

        // edge-to-edge：内容铺到刘海/状态栏下面，由 M3 背景色接管（否则刘海是一条黑）
        WindowCompat.setDecorFitsSystemWindows(window, false)
        @Suppress("DEPRECATION")
        run {
            window.statusBarColor = android.graphics.Color.TRANSPARENT
            window.navigationBarColor = android.graphics.Color.TRANSPARENT
        }

        setContent {
            SayboardM3Theme {
                M3SystemBars()
                val micGrantedState = micGranted.observeAsState(true)
                val imeGrantedState = imeGranted.observeAsState(true)
                if (micGrantedState.value && imeGrantedState.value) {
                    MainUi()
                } else {
                    GrantPermissionUi(mic = micGrantedState, ime = imeGrantedState, requestMic = {
                        ActivityCompat.requestPermissions(
                            this, arrayOf(
                                Manifest.permission.RECORD_AUDIO
                            ), PERMISSIONS_REQUEST_RECORD_AUDIO
                        )
                    }) {
                        startActivity(Intent("android.settings.INPUT_METHOD_SETTINGS"))
                    }
                }
            }
        }
    }

    @Composable
    private fun MainUi() {
        val tabs = listOf<String>(
            stringResource(id = R.string.title_models),
            stringResource(id = R.string.title_ui),
            stringResource(id = R.string.title_keyboard),
            stringResource(id = R.string.title_logic)
        )
        var selectedIndex by remember {
            mutableIntStateOf(0)
        }

        Scaffold(bottomBar = {
            NavigationBar {
                tabs.forEachIndexed { index, tab ->
                    NavigationBarItem(
                        selected = index == selectedIndex,
                        onClick = { selectedIndex = index },
                        icon = {
                            when (index) {
                                0 -> Icon(Icons.Default.GraphicEq, contentDescription = null)
                                1 -> Icon(Icons.Default.Palette, contentDescription = null)
                                2 -> Icon(Icons.Default.Keyboard, contentDescription = null)
                                else -> Icon(Icons.Default.Settings, contentDescription = null)
                            }
                        },
                        label = { Text(text = tab) }
                    )
                }
            }
        }, floatingActionButton = {
            if (selectedIndex == 0) {
                modelSettingsUi.Fab()
            }
        }) { padding ->
            Box(
                modifier = Modifier
                    .padding(padding)
                    .fillMaxSize()
            ) {
                when (selectedIndex) {
                    0 -> modelSettingsUi.Content()
                    1 -> UISettingsUi()
                    2 -> KeyboardSettingsUi()
                    3 -> LogicSettingsUi()
                }
            }
        }
    }

    fun importModel() {
        val intent = Intent(Intent.ACTION_GET_CONTENT).apply {
            type = "*/*"
            putExtra(
                Intent.EXTRA_MIME_TYPES,
                arrayOf(
                    "application/zip",
                    "application/x-bzip2",
                    "application/x-tar",
                    "application/octet-stream",
                )
            )
            addCategory(Intent.CATEGORY_OPENABLE)
        }
        //launch picker screen
        resultLauncher.launch(intent)
    }

    private var resultLauncher =
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
            if (result.resultCode == Activity.RESULT_OK) {
                // There are no request codes
                val intent: Intent = result.data ?: return@registerForActivityResult
                FileDownloader.importModel(intent.data!!, this)
            }
        }

    private fun checkPermissions() {
        micGranted.postValue(Tools.isMicrophonePermissionGranted(this))
        imeGranted.postValue(Tools.isIMEEnabled(this))
    }

    override fun onStart() {
        super.onStart()
        modelSettingsUi.onStart()
    }

    override fun onStop() {
        modelSettingsUi.onStop()
        super.onStop()
    }

    override fun onResume() {
        super.onResume()
        checkPermissions()
        modelSettingsUi.onResume()
    }

    companion object {
        /* Used to handle permission request */
        private const val PERMISSIONS_REQUEST_RECORD_AUDIO = 1
        public const val PERMISSION_REQUEST_POST_NOTIFICATIONS = 1

//        private const val FILE_PICKER_REQUEST_CODE = 1
    }
}