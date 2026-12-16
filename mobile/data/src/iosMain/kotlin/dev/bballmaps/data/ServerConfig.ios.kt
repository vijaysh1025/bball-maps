package dev.bballmaps.data

/** The iOS simulator shares the Mac's network, so localhost reaches the backend. */
actual val defaultServerBaseUrl: String = "http://localhost:8080"
