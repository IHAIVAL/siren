package com.oneuibook.siren.next

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.text.BasicText
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.sp

/** The one activity. N0: only the app shell; the player arrives in N1–N8 (docs/APP_REWRITE.md §7). */
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContent { Shell() }
    }
}

@androidx.compose.runtime.Composable
private fun Shell() {
    val dark = isSystemInDarkTheme()
    Box(Modifier.fillMaxSize().background(if (dark) Color.Black else Color.White), contentAlignment = Alignment.Center) {
        BasicText(
            "${stringResource(R.string.app_name)} ${BuildConfig.VERSION_NAME}",
            style = TextStyle(color = if (dark) Color.White else Color.Black, fontSize = 18.sp),
        )
    }
}
