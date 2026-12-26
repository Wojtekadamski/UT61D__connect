package com.wadamski.ut61dconnect.model

/**
 * Use the real available content dimensions (after system bars and app bar),
 * not the device's advertised screen size. Account for larger text as well.
 */
fun usesCompactDashboard(widthDp: Float, heightDp: Float, fontScale: Float): Boolean =
    widthDp < 600f || heightDp < 740f * fontScale.coerceAtLeast(1f)

/** A short chart viewport must scroll rather than compress the plot to zero. */
fun needsScrollableChart(heightDp: Float, fontScale: Float): Boolean =
    heightDp < 300f * fontScale.coerceAtLeast(1f)
