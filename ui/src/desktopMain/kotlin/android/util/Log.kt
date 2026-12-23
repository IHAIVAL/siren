package android.util

/** Android's log. The PC app keeps none, so nothing is written down; [to] is for whoever looks for a fault. */
object Log {
    @Volatile var to: (tag: String, text: String) -> Unit = { _, _ -> }
    @JvmStatic fun i(tag: String, text: String): Int { to(tag, text); return 0 }
}
