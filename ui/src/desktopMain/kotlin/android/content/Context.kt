package android.content

import android.content.res.Resources
import android.net.ConnectivityManager
import java.io.File
import java.util.concurrent.ConcurrentHashMap

/**
 * Android's Context, as far as the shared screens go: the app's folders, its settings and its texts. The PC app's own class
 * (com.oneuibook.siren.next.SirenApp in desktop/) is one, made with the folder it keeps its data in.
 */
open class Context(private val home: File) {
    /** What is kept. */
    val filesDir: File get() = File(home, "files").also { it.mkdirs() }
    /** What can be fetched again. */
    val cacheDir: File get() = File(home, "cache").also { it.mkdirs() }
    val applicationContext: Context get() = this
    val packageName: String get() = "com.oneuibook.siren.next"
    val resources: Resources = Resources()
    private val prefs = ConcurrentHashMap<String, SharedPreferences>()

    fun getSharedPreferences(name: String, @Suppress("UNUSED_PARAMETER") mode: Int): SharedPreferences =
        prefs.computeIfAbsent(name) { FilePreferences(File(home, "settings/$it.json")) }

    fun getString(id: Int): String = resources.getString(id)
    fun getString(id: Int, vararg args: Any?): String = resources.getString(id, *args)

    val contentResolver: ContentResolver = ContentResolver()
    val packageManager: PackageManager = PackageManager()

    /** The computer's own things under Android's names; null: a PC has none. */
    @Suppress("UNCHECKED_CAST")
    fun <T> getSystemService(what: Class<T>): T? = when (what) {
        ConnectivityManager::class.java -> ConnectivityManager as T
        else -> null
    }

    fun getSystemService(name: String): Any? = if (name == CLIPBOARD_SERVICE) ClipboardManager(this) else null

    /** One of the system's colours: the PC app knows Windows' accent; there are no others, so the app's own stand. */
    open fun getColor(id: Int): Int = throw android.content.res.Resources.NotFoundException("no system colour $id")

    /** Opens an https address in the user's browser; a text to share goes to the clipboard ([shared] says so). */
    fun startActivity(i: Intent) {
        val go = i.inner ?: i
        if (go.forApp) throw ActivityNotFoundException("phone app")
        when (go.action) {
            Intent.ACTION_VIEW -> {
                val u = go.data?.takeIf { it.scheme == "https" } ?: throw ActivityNotFoundException("${go.data?.scheme}")
                java.awt.Desktop.getDesktop().browse(java.net.URI(u.toString()))
            }
            Intent.ACTION_SEND -> {
                val t = go.extras[Intent.EXTRA_TEXT] as? String ?: throw ActivityNotFoundException("nothing to share")
                java.awt.Toolkit.getDefaultToolkit().systemClipboard.setContents(java.awt.datatransfer.StringSelection(t), null)
                shared()
            }
            else -> throw ActivityNotFoundException("${go.action}")
        }
    }

    /** After a text was copied for the user to paste; the PC app says so on its screen. */
    open fun shared() {}

    companion object {
        const val MODE_PRIVATE = 0
        const val CLIPBOARD_SERVICE = "clipboard"
    }
}
