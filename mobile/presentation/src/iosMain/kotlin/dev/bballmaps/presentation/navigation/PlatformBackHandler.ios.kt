package dev.bballmaps.presentation.navigation

import androidx.compose.runtime.Composable

@Composable
actual fun PlatformBackHandler(enabled: Boolean, onBack: () -> Unit) {
    // iOS uses the on-screen Back button; swipe-back can be added with a gesture later.
}
