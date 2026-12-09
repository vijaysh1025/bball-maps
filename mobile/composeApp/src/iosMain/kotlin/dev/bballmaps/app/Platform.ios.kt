package dev.bballmaps.app.data

/** The iOS simulator shares the Mac's network, so localhost reaches the backend. */
actual val serverBaseUrl: String = "http://localhost:8080"
