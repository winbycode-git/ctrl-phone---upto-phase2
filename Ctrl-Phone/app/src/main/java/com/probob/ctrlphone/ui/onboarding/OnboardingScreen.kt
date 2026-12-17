package com.probob.ctrlphone.ui.onboarding

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.probob.ctrlphone.data.repository.AppBlockerRepository
import com.probob.ctrlphone.data.repository.PointEconomyRepository
import com.probob.ctrlphone.domain.economy.EconomyConfig
import com.probob.ctrlphone.ui.components.ReplockIcons
import com.probob.ctrlphone.ui.components.ReplockPrimaryButton
import com.probob.ctrlphone.ui.components.ReplockStatusPill
import com.probob.ctrlphone.ui.theme.ReplockColors
import com.probob.ctrlphone.ui.theme.ReplockTextStyles
import kotlinx.coroutines.launch

class OnboardingViewModel(
    private val appBlockerRepository: AppBlockerRepository,
    private val pointEconomyRepository: PointEconomyRepository
) : ViewModel() {

    fun completeOnboarding(onDone: () -> Unit) {
        viewModelScope.launch {
            pointEconomyRepository.ensureInitialized()
            appBlockerRepository.setOnboardingCompleted(true)
            onDone()
        }
    }
}

private data class OnboardingPageData(
    val badge: String,
    val title: String,
    val description: String,
    val footnote: String
)

@Composable
fun OnboardingScreen(
    viewModel: OnboardingViewModel,
    onCompleted: () -> Unit
) {
    val pages = listOf(
        OnboardingPageData(
            badge = "01 / CONCEPT",
            title = "STOP SCROLLING.\nSTART EARNING.",
            description = "REPLOCK places an intentional friction wall in front of your most distracting apps until you put in physical movement first.",
            footnote = "Mindless habit loops broken at the source."
        ),
        OnboardingPageData(
            badge = "02 / ECONOMY",
            title = "YOUR MOVEMENT.\nYOUR REWARD.",
            description = "Physical reps convert directly into screen-time points at a transparent rate (${EconomyConfig.POINTS_PER_MINUTE} pts = 1 minute). Spend points only when you decide.",
            footnote = "Camera-verified workout engine joins in Phase 2."
        ),
        OnboardingPageData(
            badge = "03 / COMMITMENT",
            title = "TAKE CONTROL\nOF YOUR TIME.",
            description = "Select the apps you want guarded, activate transparent Android protection, and lock in your ${EconomyConfig.COMMITMENT_TARGET_DAYS}-day discipline streak.",
            footnote = "You stay in control — emergency pause is always available."
        )
    )

    val pagerState = rememberPagerState(pageCount = { pages.size })
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current
    val isLastPage = pagerState.currentPage == pages.lastIndex

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(ReplockColors.Background)
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 24.dp, vertical = 16.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = ReplockIcons.Bolt,
                    contentDescription = null,
                    tint = ReplockColors.PrimaryAccent,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = "REPLOCK",
                    style = ReplockTextStyles.MonoBadge,
                    color = ReplockColors.TextPrimary
                )
            }

            if (!isLastPage) {
                TextButton(
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        viewModel.completeOnboarding(onCompleted)
                    }
                ) {
                    Text(
                        text = "Skip",
                        style = MaterialTheme.typography.labelLarge,
                        color = ReplockColors.TextSecondary
                    )
                }
            } else {
                Spacer(Modifier.height(48.dp))
            }
        }

        HorizontalPager(
            state = pagerState,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
        ) { pageIndex ->
            val page = pages[pageIndex]
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(vertical = 12.dp),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                OnboardingIllustration(
                    pageIndex = pageIndex,
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .padding(vertical = 12.dp)
                )

                Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    ReplockStatusPill(
                        label = page.badge,
                        accentColor = ReplockColors.PrimaryAccent
                    )

                    Text(
                        text = page.title,
                        style = MaterialTheme.typography.displayMedium,
                        color = ReplockColors.TextPrimary
                    )

                    Text(
                        text = page.description,
                        style = MaterialTheme.typography.bodyLarge,
                        color = ReplockColors.TextSecondary
                    )

                    Text(
                        text = page.footnote,
                        style = ReplockTextStyles.MonoBadge,
                        color = ReplockColors.SecondaryAccent
                    )
                }
            }
        }

        Spacer(Modifier.height(20.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                repeat(pages.size) { index ->
                    val selected = pagerState.currentPage == index
                    val width by animateDpAsState(
                        targetValue = if (selected) 28.dp else 8.dp,
                        animationSpec = tween(250),
                        label = "IndicatorWidth"
                    )
                    val color by animateColorAsState(
                        targetValue = if (selected) ReplockColors.PrimaryAccent else ReplockColors.Border,
                        animationSpec = tween(250),
                        label = "IndicatorColor"
                    )
                    Box(
                        modifier = Modifier
                            .height(8.dp)
                            .width(width)
                            .clip(CircleShape)
                            .background(color)
                    )
                }
            }

            ReplockPrimaryButton(
                text = if (isLastPage) "Get Started" else "Continue",
                icon = if (isLastPage) ReplockIcons.Bolt else ReplockIcons.ChevronRight,
                onClick = {
                    if (isLastPage) {
                        viewModel.completeOnboarding(onCompleted)
                    } else {
                        scope.launch {
                            pagerState.animateScrollToPage(pagerState.currentPage + 1)
                        }
                    }
                }
            )
        }
    }
}

@Composable
private fun OnboardingIllustration(
    pageIndex: Int,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(28.dp))
            .background(ReplockColors.CardBackground)
            .border(1.dp, ReplockColors.Border, RoundedCornerShape(28.dp)),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val cx = size.width / 2f
            val cy = size.height / 2f
            val minDim = size.minDimension

            // Subtle ambient lime radial glow
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        ReplockColors.PrimaryAccent.copy(alpha = 0.14f),
                        Color.Transparent
                    ),
                    center = Offset(cx, cy),
                    radius = minDim * 0.52f
                ),
                center = Offset(cx, cy),
                radius = minDim * 0.52f
            )

            // Precision grid lines (Nothing OS / Linear aesthetic)
            val step = minDim / 6f
            var x = step
            while (x < size.width) {
                drawLine(
                    color = ReplockColors.BorderSubtle,
                    start = Offset(x, 0f),
                    end = Offset(x, size.height),
                    strokeWidth = 1f
                )
                x += step
            }
            var y = step
            while (y < size.height) {
                drawLine(
                    color = ReplockColors.BorderSubtle,
                    start = Offset(0f, y),
                    end = Offset(size.width, y),
                    strokeWidth = 1f
                )
                y += step
            }

            when (pageIndex) {
                0 -> {
                    // Phone frame + shield lock arc
                    val cardW = minDim * 0.44f
                    val cardH = minDim * 0.66f
                    drawRoundRect(
                        color = ReplockColors.CardElevated,
                        topLeft = Offset(cx - cardW / 2f, cy - cardH / 2f),
                        size = Size(cardW, cardH),
                        cornerRadius = CornerRadius(28f, 28f)
                    )
                    drawRoundRect(
                        color = ReplockColors.Border,
                        topLeft = Offset(cx - cardW / 2f, cy - cardH / 2f),
                        size = Size(cardW, cardH),
                        cornerRadius = CornerRadius(28f, 28f),
                        style = Stroke(width = 3f)
                    )
                    drawCircle(
                        color = ReplockColors.PrimaryAccent.copy(alpha = 0.25f),
                        radius = minDim * 0.19f,
                        center = Offset(cx, cy),
                        style = Stroke(width = 2.5f)
                    )
                    drawArc(
                        color = ReplockColors.PrimaryAccent,
                        startAngle = -90f,
                        sweepAngle = 250f,
                        useCenter = false,
                        topLeft = Offset(cx - minDim * 0.14f, cy - minDim * 0.14f),
                        size = Size(minDim * 0.28f, minDim * 0.28f),
                        style = Stroke(width = 10f, cap = StrokeCap.Round)
                    )
                }
                1 -> {
                    // Kinetic pulse bars -> screen time meter
                    val barCount = 5
                    val barWidth = minDim * 0.055f
                    val gap = minDim * 0.045f
                    val totalW = barCount * barWidth + (barCount - 1) * gap
                    val startX = cx - totalW / 2f
                    val heights = listOf(0.28f, 0.48f, 0.72f, 0.56f, 0.36f)
                    heights.forEachIndexed { idx, ratio ->
                        val h = minDim * 0.58f * ratio
                        val bx = startX + idx * (barWidth + gap)
                        val by = cy + (minDim * 0.24f) - h
                        drawRoundRect(
                            color = if (idx == 2) ReplockColors.PrimaryAccent else ReplockColors.SecondaryAccent.copy(alpha = 0.55f),
                            topLeft = Offset(bx, by),
                            size = Size(barWidth, h),
                            cornerRadius = CornerRadius(barWidth / 2f, barWidth / 2f)
                        )
                    }
                }
                else -> {
                    // 30-day commitment matrix (6 cols x 5 rows)
                    val cols = 6
                    val rows = 5
                    val dotRadius = minDim * 0.028f
                    val spacing = minDim * 0.095f
                    val gridW = (cols - 1) * spacing
                    val gridH = (rows - 1) * spacing
                    val originX = cx - gridW / 2f
                    val originY = cy - gridH / 2f

                    for (r in 0 until rows) {
                        for (c in 0 until cols) {
                            val idx = r * cols + c
                            val active = idx < 11
                            drawCircle(
                                color = when {
                                    idx == 10 -> ReplockColors.PrimaryAccent
                                    active -> ReplockColors.SecondaryAccent.copy(alpha = 0.75f)
                                    else -> ReplockColors.Border
                                },
                                radius = if (idx == 10) dotRadius * 1.3f else dotRadius,
                                center = Offset(originX + c * spacing, originY + r * spacing)
                            )
                        }
                    }
                }
            }
        }

        when (pageIndex) {
            0 -> Icon(
                imageVector = ReplockIcons.Lock,
                contentDescription = null,
                tint = ReplockColors.PrimaryAccent,
                modifier = Modifier.size(32.dp)
            )
            1 -> Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 18.dp)
                    .clip(RoundedCornerShape(50))
                    .background(ReplockColors.CardElevated)
                    .border(1.dp, ReplockColors.Border, RoundedCornerShape(50))
                    .padding(horizontal = 14.dp, vertical = 6.dp)
            ) {
                Text(
                    text = "${EconomyConfig.POINTS_PER_MINUTE} PTS = 1 MIN",
                    style = ReplockTextStyles.MonoBadge,
                    color = ReplockColors.PrimaryAccent,
                    fontWeight = FontWeight.Bold
                )
            }
            else -> Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 18.dp)
                    .clip(RoundedCornerShape(50))
                    .background(ReplockColors.CardElevated)
                    .border(1.dp, ReplockColors.Border, RoundedCornerShape(50))
                    .padding(horizontal = 14.dp, vertical = 6.dp)
            ) {
                Text(
                    text = "${EconomyConfig.COMMITMENT_TARGET_DAYS}-DAY PROTOCOL",
                    style = ReplockTextStyles.MonoBadge,
                    color = ReplockColors.PrimaryAccent,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}
