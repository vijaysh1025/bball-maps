package dev.bballmaps.presentation.common

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameNanos

/**
 * Lets the app erase the chart on screen before it navigates away. The chart on screen registers
 * its erase animation; App runs it, then changes the screen. If the same chart is still on screen
 * afterwards (the change kept the screen, as an Ask answer can), its restore animation redraws it.
 */
class ChartExit {
    private class Entry(val erase: suspend () -> Unit, val restore: suspend () -> Unit)

    private var current: Entry? = null

    /** Erases the chart, applies [change], then redraws the chart if it survived the change. */
    suspend fun run(change: () -> Unit) {
        val erased = current
        try { erased?.erase?.invoke() } finally { change() }
        // let the change compose: a new screen disposes the old chart and registers its own
        withFrameNanos { }
        withFrameNanos { }
        if (erased != null && current === erased) erased.restore()
    }

    internal fun register(erase: suspend () -> Unit, restore: suspend () -> Unit): () -> Unit {
        val entry = Entry(erase, restore)
        current = entry
        return { if (current === entry) current = null }
    }
}

val LocalChartExit = staticCompositionLocalOf { ChartExit() }

/**
 * Registers [erase] as the animation to play before leaving the current screen, and [restore] to
 * redraw the chart when the screen turns out to stay.
 */
@Composable
fun OnChartExit(restore: suspend () -> Unit = {}, erase: suspend () -> Unit) {
    val exit = LocalChartExit.current
    val latestErase by rememberUpdatedState(erase)
    val latestRestore by rememberUpdatedState(restore)
    DisposableEffect(exit) {
        val unregister = exit.register({ latestErase() }, { latestRestore() })
        onDispose { unregister() }
    }
}
