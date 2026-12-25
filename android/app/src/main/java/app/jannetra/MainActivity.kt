package app.jannetra

import android.os.Bundle
import android.content.Intent
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import app.jannetra.ui.AppViewModel
import app.jannetra.ui.JanApp
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    private val vm: AppViewModel by viewModels()
    private var firstStart = true

    override fun onCreate(savedInstanceState: Bundle?) {
        // Keep the splash up until settings are loaded, so there is no blank flash.
        installSplashScreen().setKeepOnScreenCondition { vm.prefs.value == null }
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        // Blocks screenshots, screen recording and the recent-apps preview. Can be turned off in You.
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                vm.prefs.collect { p ->
                    if (p?.blockShots != false) window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
                    else window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
                }
            }
        }
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.RESUMED) {
                vm.restart.collect { restart ->
                    if (restart && !isFinishing) {
                        startActivity(Intent.makeRestartActivityTask(componentName))
                        finish()
                    }
                }
            }
        }
        setContent { JanApp(vm) }
    }

    override fun onStart() {
        super.onStart()
        if (firstStart) firstStart = false else vm.refresh() // fresh data when you come back
    }

    override fun onStop() {
        super.onStop()
        // Not on rotation, and not while our own photo picker or voice screen is open.
        if (vm.prefs.value?.autoHide == true && !isChangingConfigurations && !vm.awaitingResult) vm.covered.value = true
    }

    override fun onResume() {
        super.onResume()
        vm.awaitingResult = false
    }
}
