package android.annotation

/** A word to Android's code checker; nothing on a PC. */
@Retention(AnnotationRetention.SOURCE)
annotation class SuppressLint(vararg val value: String)
