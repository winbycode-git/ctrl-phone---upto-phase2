package com.probob.ctrlphone.ui.splash

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import com.probob.ctrlphone.data.repository.AppBlockerRepository
import com.probob.ctrlphone.ui.components.ReplockIcons
import com.probob.ctrlphone.ui.theme.ReplockColors
import com.probob.ctrlphone.ui.theme.ReplockTextStyles
import kotlinx.coroutines.delay

class SplashViewModel(
    private val appBlockerRepository: AppBlockerRepository
) : ViewModel() {
    suspend fun isOnboardingCompleted(): Boolean {
        return runCatching {
            appBlockerRepository.getPreferencesSnapshot().onboardingCompleted
        }.getOrDefault(false)
    }
}

@Composable
fun SplashScreen(
    viewModel: SplashViewModel,
    onNavigateToOnboarding: () -> Unit,
    onNavigateToHome: () -> Unit
) {
    var visible by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(
        targetValue = if (visible) 1f else 0.88f,
        animationSpec = tween(550, easing = FastOutSlowInEasing),
        label = "SplashScale"
    )
    val alpha by animateFloatAsState(
        targetValue = if (visible) 1f else 0f,
        animationSpec = tween(550, easing = FastOutSlowInEasing),
        label = "SplashAlpha"
    )

    LaunchedEffect(Unit) {
        visible = true
        val completed = viewModel.isOnboardingCompleted()
        delay(650)
        if (completed) {
            onNavigateToHome()
        } else {
            onNavigateToOnboarding()
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(ReplockColors.Background),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.size(280.dp)) {
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        ReplockColors.PrimaryAccent.copy(alpha = 0.16f),
                        Color.Transparent
                    )
                )
            )
            drawCircle(
                color = ReplockColors.Border,
                radius = size.minDimension * 0.38f,
                style = Stroke(width = 1.5f)
            )
        }

        Column(
            modifier = Modifier
                .scale(scale)
                .alpha(alpha),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Box(
                modifier = Modifier.size(72.dp),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = ReplockIcons.Bolt,
                    contentDescription = "REPLOCK",
                    tint = ReplockColors.PrimaryAccent,
                    modifier = Modifier.size(48.dp)
                )
            }
            Spacer(Modifier.height(14.dp))
            Text(
                text = "REPLOCK",
                style = MaterialTheme.typography.displayMedium,
                color = ReplockColors.TextPrimary
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = "EARN YOUR SCREEN TIME",
                style = ReplockTextStyles.MonoBadge,
                color = ReplockColors.PrimaryAccent
            )
        }
    }
}
