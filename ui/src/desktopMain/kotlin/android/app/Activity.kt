package android.app

/** Android's Activity: the shared screens only pass it on to a sign-in window. The PC's sign-in is the shell's, so no context is one. */
abstract class Activity private constructor(home: java.io.File) : android.content.Context(home)
