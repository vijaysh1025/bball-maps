package dev.bballmaps.app.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.staticCompositionLocalOf

/**
 * Lets the app erase the chart on screen before it navigates away. The chart on screen registers
 * its erase animation; App runs it, then changes the screen.
 */
class ChartExit {
    private var erase: (suspend () -> Unit)? = null

    suspend fun run() { erase?.invoke() }

    internal fun register(block: suspend () -> Unit): () -> Unit {
        erase = block
        return { if (erase === block) erase = null }
    }
}

val LocalChartExit = staticCompositionLocalOf { ChartExit() }

/** Registers [erase] as the animation to play before leaving the current screen. */
@Composable
fun OnChartExit(erase: suspend () -> Unit) {
    val exit = LocalChartExit.current
    val latest by rememberUpdatedState(erase)
    DisposableEffect(exit) {
        val unregister = exit.register { latest() }
        onDispose { unregister() }
    }
}
