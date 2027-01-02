package com.oneuibook.siren.next.browse

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.browse.Press.pressable
import java.util.Calendar

/**
 * Spotify Wrapped on Home (old Wrapped.kt). The Web API has no Wrapped, so in its season (December and the first week of
 * January) a pill sits in the title's row between "Home" and the account button (user 12-03 "랩드 맨 위에 홈이랑 계정사이에
 * 올리라니깐"), in the card's colours; a tap opens Wrapped in the Spotify app (user 12-03 "어차피 실행도 안됨": the web page
 * only says to use the app).
 */
object Wrapped {
    const val URL = "https://www.spotify.com/wrapped/"
    var today: () -> Calendar = { Calendar.getInstance() }

    fun inSeason(c: Calendar = today()): Boolean {
        val m = c.get(Calendar.MONTH)
        return m == Calendar.DECEMBER || (m == Calendar.JANUARY && c.get(Calendar.DAY_OF_MONTH) <= 7)
    }

    /** The year being wrapped (last year's in January). */
    fun year(c: Calendar = today()): Int = c.get(Calendar.YEAR) - if (c.get(Calendar.MONTH) == Calendar.JANUARY) 1 else 0

    val colors = listOf(Color(0xFF2B0A6B), Color(0xFFE0115F), Color(0xFFFF7A1A))

    /** Wrapped in the Spotify app where its link opens it; else the app's home (which carries it in the season); else the web. */
    fun openApp(c: Context) {
        runCatching {
            val w = Intent(Intent.ACTION_VIEW, Uri.parse("spotify:wrapped")).setPackage("com.spotify.music")
            if (w.resolveActivity(c.packageManager) != null) { c.startActivity(w.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); return }
        }
        runCatching { c.packageManager.getLaunchIntentForPackage("com.spotify.music")?.let { c.startActivity(it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); return } }
        runCatching { c.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(URL)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
    }
}

/** The Wrapped pill (32dp, 14dp side padding, label 13sp bold + year 13sp heavy), in the season only. */
@Composable
fun WrappedPill() {
    if (!Wrapped.inSeason()) return
    val ctx = LocalContext.current
    val label = stringResource(R.string.wrapped_label)
    val year = Wrapped.year()
    Row(Modifier.height(32.dp).pressable(Press.BUTTON, { Wrapped.openApp(ctx) }).semantics { contentDescription = "$label $year" }
        .background(Brush.linearGradient(listOf(Wrapped.colors[0], Wrapped.colors[1], Wrapped.colors[2]), start = Offset(0f, Float.POSITIVE_INFINITY), end = Offset(Float.POSITIVE_INFINITY, 0f)), androidx.compose.foundation.shape.CircleShape)
        .padding(horizontal = 14.dp), verticalAlignment = Alignment.CenterVertically) {
        BasicText(label, Modifier.weight(1f, fill = false), style = TextStyle(fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Color.White), maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
        BasicText("$year", Modifier.padding(start = 5.dp), style = TextStyle(fontSize = 13.sp, fontWeight = FontWeight.Black, color = Color.White), maxLines = 1)
    }
}
