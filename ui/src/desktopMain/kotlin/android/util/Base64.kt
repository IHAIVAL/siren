package android.util

/** Android's Base64, in the forms the app uses. */
object Base64 {
    const val DEFAULT = 0
    const val NO_PADDING = 1
    const val NO_WRAP = 2
    const val URL_SAFE = 8

    @JvmStatic
    fun encodeToString(data: ByteArray, flags: Int): String {
        var e = if (flags and URL_SAFE != 0) java.util.Base64.getUrlEncoder()
            else if (flags and NO_WRAP != 0) java.util.Base64.getEncoder() else java.util.Base64.getMimeEncoder(76, byteArrayOf('\n'.code.toByte()))
        if (flags and NO_PADDING != 0) e = e.withoutPadding()
        val s = e.encodeToString(data)
        return if (flags and NO_WRAP != 0 || s.isEmpty()) s else s + "\n"
    }

    @JvmStatic
    fun decode(s: String, flags: Int): ByteArray {
        val t = s.filterNot { it.isWhitespace() }.trimEnd('=')
        return (if (flags and URL_SAFE != 0) java.util.Base64.getUrlDecoder() else java.util.Base64.getDecoder()).decode(t)
    }
}
