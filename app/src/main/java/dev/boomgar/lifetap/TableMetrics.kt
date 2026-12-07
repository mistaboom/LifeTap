package dev.boomgar.lifetap

/**
 * LifeTapTheme dimensions in logical dp. Both layout and painting use these measurements. Keep this
 * file free of Android types so hit testing and placement can run on the JVM.
 */
internal object TableMetrics {
    // Distance from the center of a flag to either circular cap, in units of its radius.
    const val flagExtension = .85f
    const val pickerDepth = 1.8f
    const val pickerCenterFraction = .51f
    const val adjustmentCenterFraction = .49f
    const val flagRadius = 18f
    const val flagSpacing = 7f
    const val pillInset = 1f
    const val pillRoundness = 1f
    const val controlRadius = 21f
    const val controlStep = 44f
    const val minimumHitRadius = 22f
    const val scoreSize = 104f
    const val scoreHalfWidth = 70f
    const val signOffset = 67f
    const val setupHubRadius = 39f
    const val playHubRadius = 32f
    const val menuRadius = 104f
    const val outerMenuRadius = 160f
    const val menuRing = 68f
    const val menuButtonRadius = 24f
    const val hubClearance = 44f
    const val edgeMargin = 10f
    const val dividerRadius = 21f
    const val dividerHitRadius = 24f
    const val dividerDragRadius = 16f
    const val dividerPosition = .66f
    const val cameraY = 18f
    const val cameraClearance = 24f
    // Trim both edges by this much where a rounded screen cuts across the corner.
    const val cornerInset = 36f
}
