package dev.bballmaps.app

import androidx.compose.runtime.Composable
import androidx.compose.ui.window.ComposeUIViewController

/** Entry point for the iOS host app (an Xcode project, added once Xcode is installed). */
fun MainViewController() = ComposeUIViewController { App() }

@Composable
actual fun PlatformBackHandler(enabled: Boolean, onBack: () -> Unit) {
    // iOS uses the on-screen Back button; swipe-back can be added with a gesture later.
}
