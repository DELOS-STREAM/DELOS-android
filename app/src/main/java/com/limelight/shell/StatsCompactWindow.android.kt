package com.limelight.shell

import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.view.Gravity
import android.view.WindowManager
import androidx.annotation.RequiresApi
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.WindowCompat
import com.limelight.shell.ui.LocalDelosColors
import com.limelight.shell.ui.LocalStage
import com.limelight.shell.ui.isTvDevice
import com.limelight.shell.ui.px
import java.util.function.Consumer

/** Compose's in-window haze cannot sample the video SurfaceView. Blur only the rounded floating window. */
@Composable
internal fun CompactStatsGlass(top: Boolean, fallback: @Composable () -> Unit, content: @Composable () -> Unit) {
    if (Build.VERSION.SDK_INT < 31 || isTvDevice(LocalContext.current)) {
        fallback()
    } else {
        CompactStatsBlurWindow(top, fallback, content)
    }
}

@RequiresApi(31)
@Composable
private fun CompactStatsBlurWindow(top: Boolean, fallback: @Composable () -> Unit, content: @Composable () -> Unit) {
    val context = LocalContext.current
    val manager = remember(context) { context.getSystemService(WindowManager::class.java) }
    var enabled by remember(manager) { mutableStateOf(manager?.isCrossWindowBlurEnabled == true) }
    DisposableEffect(manager) {
        val listener = Consumer<Boolean> { enabled = it }
        manager?.addCrossWindowBlurEnabledListener(context.mainExecutor, listener)
        onDispose { manager?.removeCrossWindowBlurEnabledListener(listener) }
    }
    if (!enabled) {
        fallback()
        return
    }
    val stage = LocalStage.current
    val inset = StreamMenuLayout.STATS_COMPACT_INSET
    val left = (inset + stage.safe.left).px
    val right = (inset + stage.safe.right).px
    val edge = (inset + if (top) stage.safe.top else stage.safe.bottom).px
    val width = stage.stageWidth.px - left - right
    if (width.value <= 0f) {
        fallback()
        return
    }
    val density = LocalDensity.current
    val radius = with(density) { 999.px.toPx() }
    val blur = with(density) { 8.px.roundToPx() }
    val offsetX = with(density) { left.roundToPx() }
    val offsetY = with(density) { edge.roundToPx() }
    val widthPx = with(density) { width.roundToPx() }
    Dialog(onDismissRequest = {}, properties = DialogProperties(
        dismissOnBackPress = false, dismissOnClickOutside = false, usePlatformDefaultWidth = false, decorFitsSystemWindows = false,
    )) {
        val window = (LocalView.current.parent as DialogWindowProvider).window
        val tint = LocalDelosColors.current.bg.copy(alpha = .72f).toArgb()
        val background = remember(radius, tint) { GradientDrawable().apply { setColor(tint); cornerRadius = radius } }
        SideEffect {
            WindowCompat.setDecorFitsSystemWindows(window, false)
            window.clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
            window.addFlags(WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN)
            window.setBackgroundDrawable(background)
            window.setBackgroundBlurRadius(blur)
            window.attributes = window.attributes.apply {
                gravity = Gravity.LEFT or if (top) Gravity.TOP else Gravity.BOTTOM
                // The window is exactly the capsule: without an explicit width it spans the screen and ignores the side insets
                this.width = widthPx
                height = WindowManager.LayoutParams.WRAP_CONTENT
                x = offsetX
                y = offsetY
                fitInsetsTypes = 0
                layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
                windowAnimations = 0
            }
        }
        Box(Modifier.width(width)) { content() }
    }
}
