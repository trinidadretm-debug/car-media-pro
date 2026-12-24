package com.carmedia.pro.presentation

import android.content.Intent
import android.os.Bundle
import android.view.View
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.carmedia.pro.core.playback.MediaPlaybackService
import com.carmedia.pro.core.theme.CarMediaProTheme
import com.carmedia.pro.core.theme.CockpitDark
import com.carmedia.pro.presentation.dashboard.DashboardScreen
import com.carmedia.pro.presentation.equalizer.EqualizerDialog
import com.carmedia.pro.presentation.radio.AddM3uDialog
import com.carmedia.pro.presentation.vehicle.VehicleControlDialog

class MainActivity : ComponentActivity() {

    private val viewModel: MainViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Immersive sticky fullscreen (hides top status bar and navigation)
        hideSystemUI()
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        // Permisos de almacenamiento/medios (USB y archivos locales): solo se piden los que faltan,
        // antes se mostraba la solicitud en cada arranque
        val wanted = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU) {
            arrayOf(
                android.Manifest.permission.READ_MEDIA_AUDIO,
                android.Manifest.permission.READ_MEDIA_VIDEO,
                // Necesario para mostrar la notificación de reproducción (Android 13+)
                android.Manifest.permission.POST_NOTIFICATIONS
            )
        } else {
            arrayOf(android.Manifest.permission.READ_EXTERNAL_STORAGE)
        }
        val missing = wanted.filter {
            checkSelfPermission(it) != android.content.pm.PackageManager.PERMISSION_GRANTED
        }
        if (missing.isNotEmpty()) {
            requestPermissions(missing.toTypedArray(), 101)
        }

        // Start Foreground Media Service
        val serviceIntent = Intent(this, MediaPlaybackService::class.java)
        startService(serviceIntent)

        setContent {
            val isNightMode by viewModel.isNightMode.collectAsState()
            val showEqualizer by viewModel.showEqualizerDialog.collectAsState()
            val showVehicle by viewModel.showVehicleDialog.collectAsState()
            val showAddM3u by viewModel.showAddM3uDialog.collectAsState()
            val canBusLogs by viewModel.canBusLogs.collectAsState()

            CarMediaProTheme(darkTheme = isNightMode) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = CockpitDark
                ) {
                    DashboardScreen(viewModel = viewModel)

                    if (showEqualizer) {
                        EqualizerDialog(
                            equalizerManager = viewModel.mediaSourceManager.equalizerManager,
                            audioSessionId = viewModel.mediaSourceManager.player.audioSessionId,
                            onDismiss = { viewModel.showEqualizerDialog.value = false }
                        )
                    }

                    if (showVehicle) {
                        VehicleControlDialog(
                            vehicleControlManager = viewModel.vehicleControlManager,
                            canBusLogs = canBusLogs,
                            onDismiss = { viewModel.showVehicleDialog.value = false }
                        )
                    }

                    if (showAddM3u) {
                        AddM3uDialog(
                            onImportUrl = { url -> viewModel.importM3uFromUrl(url) },
                            onImportFile = { uri ->
                                try {
                                    contentResolver.openInputStream(uri)?.let { viewModel.importM3uFromStream(it) }
                                } catch (e: Exception) {
                                    viewModel.importStatusMessage.value = "No se pudo abrir el archivo"
                                }
                            },
                            onDismiss = { viewModel.showAddM3uDialog.value = false }
                        )
                    }
                }
            }
        }
    }

    // Teclas del volante / unidad principal: se atienden aquí una sola vez (antes también en onKeyDown)
    override fun dispatchKeyEvent(event: android.view.KeyEvent): Boolean {
        val vehicle = viewModel.vehicleControlManager
        if (vehicle.isMappedKey(event.keyCode)) {
            if (event.action == android.view.KeyEvent.ACTION_DOWN) {
                vehicle.handleKeyEvent(event.keyCode, event.repeatCount)
            }
            // También se consume ACTION_UP para que el sistema no procese la misma tecla
            return true
        }
        return super.dispatchKeyEvent(event)
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) {
            hideSystemUI()
        }
    }

    override fun onStop() {
        super.onStop()
        viewModel.savePlaybackState()
    }

    override fun onDestroy() {
        // Salir con "Atrás" cierra la app: se detiene el audio y el servicio. El estado ya se guardó en
        // onStop (con was_playing=true), así que al volver a abrir la app retoma lo que sonaba.
        if (isFinishing && !isChangingConfigurations) {
            viewModel.mediaSourceManager.player.run {
                pause()
                stop()
            }
            stopService(Intent(this, MediaPlaybackService::class.java))
        }
        super.onDestroy()
    }

    private fun hideSystemUI() {
        WindowCompat.setDecorFitsSystemWindows(window, false)
        val controller = WindowInsetsControllerCompat(window, window.decorView)
        controller.hide(WindowInsetsCompat.Type.systemBars())
        controller.systemBarsBehavior =
            WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE

        @Suppress("DEPRECATION")
        window.decorView.systemUiVisibility = (
            View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                or View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                or View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                or View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                or View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                or View.SYSTEM_UI_FLAG_FULLSCREEN
        )
    }
}

