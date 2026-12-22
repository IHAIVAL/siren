package com.oneuibook.siren.next.look

import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.nativeCanvas

/** The canvas the shared drawing draws with (android.graphics): on the phone, the one under Compose's. */
val Canvas.androidCanvas: android.graphics.Canvas get() = nativeCanvas
