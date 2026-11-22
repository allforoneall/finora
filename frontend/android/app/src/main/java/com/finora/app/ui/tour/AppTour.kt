package com.finora.app.ui.tour

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.finora.app.ui.auth.FinoraMark
import com.finora.app.ui.components.PrimaryButton
import com.finora.app.ui.components.SecondaryButton
import com.finora.app.ui.theme.Finora
import kotlin.math.roundToInt

/** Parts of the main screen a tour step can point at. */
enum class TourTarget { Hero, QuickActions, RecentBills, Tabs, Account, AdvisorAsk, AdvisorActions, AdvisorPortfolio, AdvisorHelp }

/** A step without a [target] is shown as a card in the middle of the screen. */
data class TourStep(val target: TourTarget?, val title: String, val body: String)

val HomeTour = listOf(
    TourStep(
        null,
        "Welcome to Finora",
        "Here's a quick look around. It takes under a minute, and you can skip it or replay it from Account anytime.",
    ),
    TourStep(
        TourTarget.Hero,
        "Your best tax regime",
        "Finora compares the old and new regimes and shows which one costs you less. Tap the year to switch tax years.",
    ),
    TourStep(
        TourTarget.QuickActions,
        "Start here",
        "Upload your Form 16 or enter your income to get your numbers. Add bills to claim deductions, and open Ideas for ways to save more.",
    ),
    TourStep(
        TourTarget.RecentBills,
        "Your bills",
        "Receipts for insurance, rent, tuition or donations show up here. Each one can lower your tax.",
    ),
    TourStep(
        TourTarget.Tabs,
        "Find your way",
        "Home is your summary, Insights breaks down your tax and helps you file, Bills keeps every receipt, and AI Advisor plans withdrawals, loans and investments.",
    ),
    TourStep(
        TourTarget.Account,
        "Your account",
        "Tap your initials for KYC, income, privacy and security. Choose \"Take the app tour\" there to see this again.",
    ),
)

val AdvisorTour = listOf(
    TourStep(
        null,
        "Meet your AI Advisor",
        "It works out what to sell, borrow or invest from your own numbers and current tax rules, then explains why. It never buys, sells or applies for anything for you.",
    ),
    TourStep(
        TourTarget.AdvisorAsk,
        "Ask in your own words",
        "Type something like \"I need 2 lakh for 12 months\", or tap a suggestion. Questions about terms like LTCG or exit load get a plain answer.",
    ),
    TourStep(
        TourTarget.AdvisorActions,
        "Or pick what you need",
        "Need money compares loans with selling. Withdraw finds the sale with the least tax and charges. Invest splits money by goal, time and comfort with risk.",
    ),
    TourStep(
        TourTarget.AdvisorPortfolio,
        "Add your investments first",
        "Enter your funds and shares with when you bought them, and a few details about your situation. Fund prices come from AMFI, so tax on each sale is exact.",
    ),
    TourStep(
        TourTarget.AdvisorHelp,
        "Every number is explained",
        "Plans show where each figure came from and how fresh it is. Tap here anytime to see this guide again.",
    ),
)

@Stable
class TourController(val steps: List<TourStep>) {
    /** Index into [steps], or null while no tour is showing. */
    var step by mutableStateOf<Int?>(null)
        private set

    internal val bounds = mutableStateMapOf<TourTarget, Rect>()
    internal val anchors = mutableMapOf<TourTarget, Anchor>()

    val active: Boolean get() = step != null

    fun start() {
        step = 0
    }

    fun stop() {
        step = null
    }

    /** Returns false once the last step is passed, which ends the tour. */
    fun next(): Boolean {
        val current = step ?: return false
        return if (current + 1 < steps.size) {
            step = current + 1
            true
        } else {
            step = null
            false
        }
    }

    fun back() {
        step = step?.let { (it - 1).coerceAtLeast(0) }
    }

    @OptIn(ExperimentalFoundationApi::class)
    internal class Anchor(val requester: BringIntoViewRequester) {
        var size = IntSize.Zero
    }
}

val LocalTour = staticCompositionLocalOf<TourController?> { null }

/** Marks this element as [target] so the tour can scroll to it and spotlight it. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun Modifier.tourTarget(target: TourTarget): Modifier {
    val tour = LocalTour.current ?: return this
    val anchor = remember { TourController.Anchor(BringIntoViewRequester()) }
    DisposableEffect(tour, target) {
        tour.anchors[target] = anchor
        onDispose {
            if (tour.anchors[target] === anchor) {
                tour.anchors.remove(target)
                tour.bounds.remove(target)
            }
        }
    }
    return this
        .bringIntoViewRequester(anchor.requester)
        .onGloballyPositioned { coordinates ->
            anchor.size = coordinates.size
            val rect = coordinates.boundsInRoot()
            if (tour.bounds[target] != rect) tour.bounds[target] = rect
        }
}

/**
 * Dims the screen except for the current step's target and explains it in a card. Blocks touches to the app
 * underneath; system back goes to the previous step, or skips the tour from the first one.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun TourOverlay(tour: TourController, onEnd: () -> Unit) {
    val index = tour.step
    AnimatedVisibility(visible = index != null, enter = fadeIn(tween(250)), exit = fadeOut(tween(200))) {
        // Keeps the last step on screen while the overlay fades out.
        var shown by remember { mutableIntStateOf(0) }
        if (index != null) shown = index
        val step = tour.steps[shown]
        val target = step.target?.let { tour.bounds[it] }
        val density = LocalDensity.current

        BackHandler(enabled = index != null) {
            if (shown == 0) {
                tour.stop()
                onEnd()
            } else {
                tour.back()
            }
        }
        LaunchedEffect(shown) {
            val anchor = step.target?.let { tour.anchors[it] } ?: return@LaunchedEffect
            with(density) {
                // Leaves room above for the card and below for the floating tab bar.
                anchor.requester.bringIntoView(
                    Rect(0f, -24.dp.toPx(), anchor.size.width.toFloat(), anchor.size.height + 150.dp.toPx()),
                )
            }
        }

        var origin by remember { mutableStateOf(Offset.Zero) }
        BoxWithConstraints(
            Modifier
                .fillMaxSize()
                .onGloballyPositioned { origin = it.boundsInRoot().topLeft }
                .pointerInput(Unit) { detectTapGestures { } }
                .semantics { paneTitle = "App tour" },
        ) {
            val spot = target?.translate(-origin.x, -origin.y)
            Spotlight(spot)

            val screenHeight = constraints.maxHeight.toFloat()
            val topInset = WindowInsets.safeDrawing.getTop(density).toFloat()
            val bottomInset = WindowInsets.safeDrawing.getBottom(density).toFloat()
            val gap = with(density) { 20.dp.toPx() }
            var cardHeight by remember { mutableIntStateOf(0) }
            val cardTop = when {
                spot == null -> (screenHeight - cardHeight) / 2f
                spot.center.y > screenHeight / 2f -> spot.top - gap - cardHeight
                else -> spot.bottom + gap
            }.coerceIn(topInset + gap, (screenHeight - bottomInset - gap - cardHeight).coerceAtLeast(topInset + gap))
            val animatedTop by animateFloatAsState(cardTop, tween(320), label = "tourCard")

            TourCard(
                step = step,
                index = shown,
                count = tour.steps.size,
                onSkip = { tour.stop(); onEnd() },
                onBack = tour::back,
                onNext = { if (!tour.next()) onEnd() },
                modifier = Modifier
                    .offset { IntOffset(0, animatedTop.roundToInt()) }
                    .padding(horizontal = 20.dp)
                    .onSizeChanged { cardHeight = it.height },
            )
        }
    }
}

@Composable
private fun Spotlight(rect: Rect?) {
    val density = LocalDensity.current
    val pad = with(density) { 8.dp.toPx() }
    val maxCorner = with(density) { 28.dp.toPx() } + pad
    val spec = tween<Float>(350)
    val left by animateFloatAsState(rect?.left ?: 0f, spec, label = "spotL")
    val top by animateFloatAsState(rect?.top ?: 0f, spec, label = "spotT")
    val right by animateFloatAsState(rect?.right ?: 0f, spec, label = "spotR")
    val bottom by animateFloatAsState(rect?.bottom ?: 0f, spec, label = "spotB")
    val pulse = rememberInfiniteTransition(label = "spotPulse")
    val glow by pulse.animateFloat(0.35f, 0.9f, infiniteRepeatable(tween(1100), RepeatMode.Reverse), label = "spotGlow")

    Canvas(
        Modifier
            .fillMaxSize()
            .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen },
    ) {
        drawRect(Color.Black.copy(alpha = 0.74f))
        if (rect == null) return@Canvas
        val hole = Rect(left - pad, top - pad, right + pad, bottom + pad)
        val corner = CornerRadius(minOf(maxCorner, hole.width / 2f, hole.height / 2f))
        drawRoundRect(Color.Transparent, hole.topLeft, hole.size, corner, blendMode = BlendMode.Clear)
        drawRoundRect(
            Finora.AccentSoft.copy(alpha = glow),
            hole.topLeft,
            Size(hole.width, hole.height),
            corner,
            style = Stroke(width = 2.dp.toPx()),
        )
    }
}

@Composable
private fun TourCard(
    step: TourStep,
    index: Int,
    count: Int,
    onSkip: () -> Unit,
    onBack: () -> Unit,
    onNext: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val first = index == 0
    val last = index == count - 1
    Column(
        modifier
            .fillMaxWidth()
            .background(Finora.SurfaceRaised, Finora.CardShape)
            .border(1.dp, Finora.Accent.copy(alpha = 0.6f), Finora.CardShape)
            .padding(20.dp)
            .animateContentSize()
            .semantics { liveRegion = LiveRegionMode.Polite },
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (first) {
                FinoraMark(36.dp)
                Spacer(Modifier.width(12.dp))
            }
            Text(
                if (first) "Quick tour" else "Step $index of ${count - 1}",
                style = MaterialTheme.typography.labelMedium,
                color = Finora.AccentSoft,
                modifier = Modifier.weight(1f),
            )
            if (!last) {
                TextButton(onClick = onSkip) {
                    Text(if (first) "Not now" else "Skip tour", color = Finora.Muted)
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        Text(step.title, style = MaterialTheme.typography.titleLarge, color = Finora.Text)
        Spacer(Modifier.height(6.dp))
        Text(step.body, style = MaterialTheme.typography.bodyMedium, color = Finora.Text.copy(alpha = 0.85f))
        Spacer(Modifier.height(16.dp))
        if (!first) {
            StepDots(index, count)
            Spacer(Modifier.height(16.dp))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            if (!first) SecondaryButton("Back", Modifier.weight(1f), onClick = onBack)
            PrimaryButton(
                when {
                    first -> "Show me around"
                    last -> "Got it"
                    else -> "Next"
                },
                Modifier.weight(if (first) 2f else 1f),
                onClick = onNext,
            )
        }
    }
}

/** One dot per step after the welcome card; the current one is a longer pill. */
@Composable
private fun StepDots(index: Int, count: Int) {
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
        for (i in 1 until count) {
            val current = i == index
            val width by animateFloatAsState(if (current) 22f else 8f, label = "dot")
            Box(
                Modifier
                    .size(width = width.dp, height = 8.dp)
                    .background(
                        if (i <= index) Finora.Accent else Finora.Border,
                        if (current) Finora.PillShape else CircleShape,
                    ),
            )
        }
    }
}
