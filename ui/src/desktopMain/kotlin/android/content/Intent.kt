package android.content

import android.net.Uri

/** Android's Intent, as far as the shared screens use it: an address to open, or a text to hand on. */
class Intent(val action: String? = null, val data: Uri? = null) {
    internal val extras = HashMap<String, Any>()
    internal var inner: Intent? = null
    private var inApp: String? = null

    /** Meant for one phone app alone: nothing on a PC, so [Context.startActivity] says it is not there. */
    fun setPackage(name: String): Intent { inApp = name; return this }
    fun setType(@Suppress("UNUSED_PARAMETER") type: String): Intent = this
    fun addFlags(@Suppress("UNUSED_PARAMETER") flags: Int): Intent = this
    fun putExtra(key: String, value: String): Intent { extras[key] = value; return this }
    fun putExtra(key: String, value: Uri): Intent { extras[key] = value; return this }
    internal val forApp: Boolean get() = inApp != null
    fun resolveActivity(@Suppress("UNUSED_PARAMETER") pm: PackageManager): Any? = null

    companion object {
        const val ACTION_VIEW = "android.intent.action.VIEW"
        const val ACTION_SEND = "android.intent.action.SEND"
        const val EXTRA_TEXT = "android.intent.extra.TEXT"
        const val EXTRA_REFERRER = "android.intent.extra.REFERRER"
        const val FLAG_ACTIVITY_NEW_TASK = 0x10000000
        fun createChooser(target: Intent, @Suppress("UNUSED_PARAMETER") title: CharSequence?): Intent = Intent().also { it.inner = target }
    }
}

class ActivityNotFoundException(what: String) : RuntimeException(what)

/** Which phone apps are there: none. */
class PackageManager internal constructor() {
    fun getLaunchIntentForPackage(@Suppress("UNUSED_PARAMETER") name: String): Intent? = null
}
