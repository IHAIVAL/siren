package com.oneuibook.siren.next.look

import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.nativeCanvas

/** The canvas the shared drawing draws with (android.graphics): on the PC, its stand-in over the window's. */
val Canvas.androidCanvas: android.graphics.Canvas get() = android.graphics.Canvas(nativeCanvas)
