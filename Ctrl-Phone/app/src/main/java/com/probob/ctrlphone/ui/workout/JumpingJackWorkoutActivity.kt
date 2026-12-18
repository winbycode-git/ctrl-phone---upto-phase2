package com.probob.ctrlphone.ui.workout

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.lifecycle.ViewModelProvider
import com.probob.ctrlphone.ReplockApplication
import com.probob.ctrlphone.ui.ReplockViewModelFactory
import com.probob.ctrlphone.ui.theme.CtrlPhoneTheme

class JumpingJackWorkoutActivity : ComponentActivity() {

    private val viewModel: JumpingJackWorkoutViewModel by lazy {
        val app = application as ReplockApplication
        ViewModelProvider(this, ReplockViewModelFactory(app, app.container))[JumpingJackWorkoutViewModel::class.java]
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val targetAppName = intent?.getStringExtra(EXTRA_TARGET_APP_NAME).orEmpty()
        val returnLabel = if (targetAppName.isNotBlank()) {
            "Back to $targetAppName Lock"
        } else {
            "Return to Dashboard"
        }

        setContent {
            CtrlPhoneTheme {
                JumpingJackWorkoutScreen(
                    viewModel = viewModel,
                    returnButtonLabel = returnLabel,
                    onExit = { finish() },
                )
            }
        }
    }

    companion object {
        private const val EXTRA_TARGET_APP_NAME = "extra_target_app_name"

        fun createIntent(context: Context, targetAppName: String = ""): Intent {
            return Intent(context, JumpingJackWorkoutActivity::class.java).apply {
                putExtra(EXTRA_TARGET_APP_NAME, targetAppName)
            }
        }
    }
}
