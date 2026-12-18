package com.probob.ctrlphone.ui.lock

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.lifecycleScope
import com.probob.ctrlphone.ReplockApplication
import com.probob.ctrlphone.service.blocking.LockScreenLauncher
import com.probob.ctrlphone.ui.ReplockViewModelFactory
import com.probob.ctrlphone.ui.theme.CtrlPhoneTheme
import com.probob.ctrlphone.ui.workout.WorkoutSelectionActivity
import kotlinx.coroutines.launch

class LockScreenActivity : ComponentActivity() {

    private val viewModel: LockViewModel by lazy {
        val app = application as ReplockApplication
        ViewModelProvider(this, ReplockViewModelFactory(app, app.container))[LockViewModel::class.java]
    }

    private var currentPackageName: String = ""
    private var currentAppName: String = ""

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        applyIntentExtras(intent)

        onBackPressedDispatcher.addCallback(
            this,
            object : OnBackPressedCallback(true) {
                override fun handleOnBackPressed() {
                    navigateToDeviceHome()
                }
            }
        )

        setContent {
            CtrlPhoneTheme {
                LockScreen(
                    viewModel = viewModel,
                    isPreviewMode = false,
                    onStartWorkout = {
                        startActivity(WorkoutSelectionActivity.createIntent(this, currentAppName))
                    },
                    onReturnHome = { navigateToDeviceHome() },
                    onUnlocked = { unlockedPkg -> openUnlockedPackage(unlockedPkg) }
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        applyIntentExtras(intent)
    }

    override fun onResume() {
        super.onResume()
        val pkg = currentPackageName
        if (pkg.isNotBlank()) {
            lifecycleScope.launch {
                val stillLocked = viewModel.shouldStayLocked(pkg)
                if (!stillLocked) {
                    finish()
                }
            }
        }
    }

    private fun applyIntentExtras(intent: Intent?) {
        val pkg = intent?.getStringExtra(LockScreenLauncher.EXTRA_TARGET_PACKAGE).orEmpty()
        val appName = intent?.getStringExtra(LockScreenLauncher.EXTRA_TARGET_APP_NAME).orEmpty()
        currentPackageName = pkg
        currentAppName = appName
        viewModel.setTargetApp(pkg, appName)
    }

    private fun openUnlockedPackage(packageName: String) {
        if (packageName.isNotBlank()) {
            val launchIntent = packageManager.getLaunchIntentForPackage(packageName)?.apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
            }
            if (launchIntent != null) {
                runCatching { startActivity(launchIntent) }
            }
        }
        finish()
    }

    private fun navigateToDeviceHome() {
        val homeIntent = Intent(Intent.ACTION_MAIN).apply {
            addCategory(Intent.CATEGORY_HOME)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        }
        runCatching { startActivity(homeIntent) }
        finish()
    }
}
