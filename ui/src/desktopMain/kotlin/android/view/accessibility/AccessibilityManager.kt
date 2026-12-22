package android.view.accessibility

/** Android's screen reader state; [android.content.Context.getSystemService] gives none on a PC. */
class AccessibilityManager private constructor() {
    val isTouchExplorationEnabled: Boolean get() = false
    fun interface TouchExplorationStateChangeListener { fun onTouchExplorationStateChanged(enabled: Boolean) }
    fun addTouchExplorationStateChangeListener(@Suppress("UNUSED_PARAMETER") l: TouchExplorationStateChangeListener): Boolean = false
    fun removeTouchExplorationStateChangeListener(@Suppress("UNUSED_PARAMETER") l: TouchExplorationStateChangeListener): Boolean = false
}
