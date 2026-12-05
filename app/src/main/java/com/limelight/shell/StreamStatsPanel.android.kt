package com.limelight.shell

import com.limelight.shell.platform.Activity
import android.view.ViewGroup
import android.widget.LinearLayout
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import com.limelight.ps.PsConnection
import com.limelight.shell.ps.playStationColors
import com.limelight.shell.ui.DelosColors
import com.limelight.shell.ui.LocalReducedMotion
import com.limelight.shell.ui.StageInsets
import com.limelight.shell.ui.delosColors
import com.limelight.shell.ui.systemAccentHue
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import com.limelight.shell.ui.LocalDelosColors
import androidx.compose.ui.platform.ComposeView
import com.limelight.shell.data.ProfileStore
import com.limelight.shell.settings.AppearanceStore
import com.limelight.shell.ui.LocalStage
import com.limelight.shell.ui.StageMetrics
import com.limelight.shell.ui.StagePlanner

/**
 * The statistics panel ([StreamStatsContent]) in the stream's performance overlay container, so showing and hiding it with the
 * overlay setting or the stream menu's Overlay works as before.
 */
class StreamStatsPanel internal constructor(
    private val view: ComposeView,
    private val container: ViewGroup,
    private val position: StatsPosition,
    compact: Boolean,
    colors: DelosColors = delosColors(com.limelight.shell.settings.Appearance(), null),
    initiallyEnabled: Boolean = true,
) {
    private val content = StreamStatsContent(position, compact, colors)
    private val enabled = mutableStateOf(initiallyEnabled)

    fun setEnabled(visible: Boolean) {
        enabled.value = visible
    }

    private val menuOpen = mutableStateOf(false)

    /**
     * The stream menu is open: Full in the top-left corner rolls up to its header (so the player sees it is on) and unrolls when
     * the menu closes; Compact, and Full elsewhere (the Screenshot button and the dock), hide so nothing touches the menu (owner, 2026-12-05).
     */
    fun setMenuOpen(open: Boolean) {
        menuOpen.value = open
        content.body.targetState = !open
    }

    /** Called from the decoder's thread. */
    fun update(next: StreamStats) {
        view.post { content.stats.value = next }
    }

    /** Debug previews: sets the numbers without the post to the view. */
    internal fun show(next: StreamStats) {
        content.stats.value = next
    }

    /** Switches between the full panel and the compact line (the stream menu's Overlay). */
    fun setCompact(compact: Boolean) {
        content.compactState.value = compact
        applyGravity()
    }

    private fun applyGravity() {
        (container.layoutParams as? android.widget.FrameLayout.LayoutParams)?.let {
            it.gravity = if (position.top) android.view.Gravity.TOP else android.view.Gravity.BOTTOM
            container.layoutParams = it
        }
    }

    @Composable
    internal fun Content() = content.Content()

    companion object {
        @JvmStatic
        fun attach(activity: Activity, container: ViewGroup, compact: Boolean, enabled: Boolean): StreamStatsPanel {
            val view = ComposeView(activity)
            val settings = ProfileStore.currentSettings(activity)
            val appearance = AppearanceStore { settings }.appearance.value
            // The corner is a per-game setting: this game's launch values over the profile
            val colors = if (activity.intent.hasExtra(PsConnection.EXTRA_CONSOLE)) playStationColors()
                else delosColors(appearance, systemAccentHue(activity))
            val panel = StreamStatsPanel(view, container, StatsPosition.read(com.limelight.shell.settings.GameSettingsStore.overlay(activity, settings)), compact, colors, enabled)
            panel.applyGravity()
            val metrics = activity.resources.displayMetrics
            // The stage the rest of the new UI is laid out on (the stream menu's Stage plans it the same way), so the panel keeps its
            // size and place relative to the menu on every window shape
            val plan = StagePlanner.plan(metrics.widthPixels / metrics.density, metrics.heightPixels / metrics.density)
            view.setContent {
                val density = LocalDensity.current
                val direction = LocalLayoutDirection.current
                val insets = WindowInsets.safeDrawing
                fun stage(pixels: Int) = StagePlanner.insetToStage(pixels, density.density, plan.dpPerPx)
                val safe = StageInsets(stage(insets.getLeft(density, direction)), stage(insets.getTop(density)),
                    stage(insets.getRight(density, direction)), stage(insets.getBottom(density)))
                CompositionLocalProvider(
                    LocalStage provides StageMetrics(plan.dpPerPx, appearance.uiScale / 100f, plan.stageWidth, plan.stageHeight, plan.shape, safe),
                    LocalReducedMotion provides appearance.reducedMotion,
                    LocalDelosColors provides colors,
                ) {
                    if (panel.enabled.value && (!panel.menuOpen.value || (!panel.content.compactState.value && panel.position.top && panel.position.start))) {
                        if (panel.content.compactState.value && panel.content.stats.value != null) {
                            CompactStatsGlass(panel.position.top, fallback = { panel.Content() }) { panel.content.Content(windowGlass = true) }
                        } else {
                            panel.Content()
                        }
                    }
                }
            }
            container.addView(view, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
            return panel
        }
    }
}
