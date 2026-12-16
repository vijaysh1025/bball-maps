package dev.bballmaps.app

import androidx.compose.ui.window.ComposeUIViewController
import dev.bballmaps.app.di.initKoin
import platform.UIKit.UIViewController

/** Entry point for the iOS host app (an Xcode project, added once Xcode is installed). */
fun MainViewController(): UIViewController {
    initKoin()
    return ComposeUIViewController { BballMapsApp() }
}
