// LOCALITY_CHECK_ONLY

import org.jetbrains.kotlin.formver.plugin.Borrowed

fun outer(x: @Borrowed Any) {
    @Suppress("UNUSED_EXPRESSION")
    fun named() { x }
}
