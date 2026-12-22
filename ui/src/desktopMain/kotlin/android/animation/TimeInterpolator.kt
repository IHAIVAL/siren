package android.animation

/** Android's TimeInterpolator: how far a move has come at a share of its time. */
fun interface TimeInterpolator { fun getInterpolation(input: Float): Float }
