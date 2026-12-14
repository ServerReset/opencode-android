package ai.opencode.feature.auto

/** How the driver is talking to the car UI. */
enum class CarInput { Voice, Keyboard }

/**
 * Adaptive sizes for the car screen: two panes on a wide head unit, one on a narrow
 * split window, and targets that grow with the display. Pure, so the breakpoints are
 * unit tested; the composables pass the window's dp size in.
 */
object CarHomeLayout {
    /** At or above this width the session rail and the chat sit side by side. */
    const val twoPaneWidthDp: Float = 900f

    /** The reference head unit: 1280x720. */
    const val referenceWidthDp: Float = 1280f
    const val referenceHeightDp: Float = 720f

    fun panes(widthDp: Float): Int = if (widthDp >= twoPaneWidthDp) 2 else 1

    /** 1.0 at the reference size; bigger screens get bigger targets, small ones shrink a little. */
    fun scale(widthDp: Float, heightDp: Float): Float =
        minOf(widthDp / referenceWidthDp, heightDp / referenceHeightDp).coerceIn(0.85f, 1.5f)

    fun railWidthDp(scale: Float): Float = 340f * scale

    /** The keyboard is only offered while parked; driving is voice-only. */
    fun input(isParked: Boolean, wantsKeyboard: Boolean): CarInput =
        if (isParked && wantsKeyboard) CarInput.Keyboard else CarInput.Voice

    /** Type never shrinks below its base size, and grows at most 1.6x. */
    fun typeSp(baseSp: Float, scale: Float): Float = (baseSp * maxOf(1f, scale)).coerceAtMost(baseSp * 1.6f)
}
