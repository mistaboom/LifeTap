package dev.boomgar.lifetap

/**
 * LifeTapTheme dimensions in logical dp. Both layout and painting use these measurements. Keep this
 * file free of Android types so hit testing and placement can run on the JVM.
 */
internal object TableMetrics {
    // Distance from the center of a flag to either circular cap, in units of its radius.
    const val flagExtension = .85f
    const val flagSpacing = 7f
    const val pillInset = 1f
    const val pillRoundness = 1f
    // The painted stack, crown and flag disks share a diameter. Leave room for the
    // inset and touch padding around the artwork.
    const val diskRadius = 20f
    const val flagRadius = diskRadius
    const val controlRadius = diskRadius + pillInset
    const val controlStep = 44f
    const val minimumHitRadius = 22f
    const val scoreSize = 104f
    const val scoreHalfWidth = 70f
    const val signOffset = 67f
    // Every dial uses the same center and equal-width rings, even on smaller boards.
    const val hubRadius = 2f * diskRadius
    const val ringWidth = 3f * diskRadius
    const val menuRadius = hubRadius + ringWidth
    const val outerMenuRadius = menuRadius + ringWidth
    const val hubClearance = hubRadius + 4f
    const val primarySymbols = 5

    fun dialScale(width: Float, height: Float) =
        minOf(1f, minOf(width, height) * .40f / outerMenuRadius)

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
