package com.probob.ctrlphone.ui.workout

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.lifecycle.ViewModelProvider
import com.probob.ctrlphone.ReplockApplication
import com.probob.ctrlphone.domain.exercise.ExerciseType
import com.probob.ctrlphone.ui.ReplockViewModelFactory
import com.probob.ctrlphone.ui.theme.CtrlPhoneTheme

class WorkoutSelectionActivity : ComponentActivity() {

    private val viewModel: WorkoutSelectionViewModel by lazy {
        val app = application as ReplockApplication
        ViewModelProvider(this, ReplockViewModelFactory(app, app.container))[WorkoutSelectionViewModel::class.java]
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val targetAppName = intent?.getStringExtra(EXTRA_TARGET_APP_NAME).orEmpty()

        setContent {
            CtrlPhoneTheme {
                WorkoutSelectionScreen(
                    viewModel = viewModel,
                    targetAppName = targetAppName,
                    onSelectExercise = { type ->
                        when (type) {
                            ExerciseType.SQUAT -> {
                                startActivity(SquatWorkoutActivity.createIntent(this, targetAppName))
                                finish()
                            }
                            ExerciseType.PUSH_UP -> {
                                startActivity(PushUpWorkoutActivity.createIntent(this, targetAppName))
                                finish()
                            }
                            ExerciseType.PLANK -> {
                                startActivity(PlankWorkoutActivity.createIntent(this, targetAppName))
                                finish()
                            }
                            ExerciseType.JUMPING_JACK -> {
                                startActivity(JumpingJackWorkoutActivity.createIntent(this, targetAppName))
                                finish()
                            }
                        }
                    },
                    onBack = { finish() },
                )
            }
        }
    }

    companion object {
        private const val EXTRA_TARGET_APP_NAME = "extra_target_app_name"

        fun createIntent(context: Context, targetAppName: String = ""): Intent {
            return Intent(context, WorkoutSelectionActivity::class.java).apply {
                putExtra(EXTRA_TARGET_APP_NAME, targetAppName)
            }
        }
    }
}
