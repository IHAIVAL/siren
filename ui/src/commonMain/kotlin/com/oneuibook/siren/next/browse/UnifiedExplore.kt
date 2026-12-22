package com.oneuibook.siren.next.browse

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.browse.Press.pressable
import com.oneuibook.siren.next.state.Source

/** 통합 모드's explore: one source's explore page at a time, the sources as chips over it; the last one picked is kept. */
object UnifiedExplore {
    private const val PREF = "uexplore_source"
    const val TAG_SOURCES = "explore_sources"
    const val TAG_AGAIN = "explore_again"
    /** A page narrower than this has no room for the words of "새로 추천" beside three chips. */
    private const val WORDS_DP = 400f

    fun sources(m: BrowseModel): List<Source> = listOf(Source.SPOTIFY, Source.YTM, Source.LOCAL).filter { it != Source.LOCAL || m.local != null }

    /** The source to show: the one picked last, else the first in the play order. */
    fun source(m: BrowseModel): Source {
        val all = sources(m)
        return Source.ofPrefix(m.prefs.getString(PREF, null).orEmpty())?.takeIf { it in all } ?: UnifiedLibrary.order(m).firstOrNull { it in all } ?: all.first()
    }

    fun pick(m: BrowseModel, s: Source) = m.prefs.edit().putString(PREF, s.prefix).apply()

    @Composable
    fun Page(m: BrowseModel, a: BrowseActions, padding: PaddingValues) {
        var now by remember { mutableStateOf(source(m)) }
        val head: ExploreHead = { again -> Sources(sources(m), now, { now = it; pick(m, it) }, again) }
        // (each source's page stays where it was scrolled to)
        rememberSaveableStateHolder().SaveableStateProvider(now.prefix) {
            when (now) {
                Source.SPOTIFY -> ExplorePage(m, a, padding, m.refresh, head)
                Source.YTM -> YtmHome.Explore(m, a, padding, head)
                Source.LOCAL -> LocalPages.Explore(m, a, padding, head)
            }
        }
    }

    @Composable
    private fun Sources(all: List<Source>, now: Source, pick: (Source) -> Unit, again: (() -> Unit)?) {
        Row(Modifier.fillMaxWidth().testTag(TAG_SOURCES).padding(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 2.dp), verticalAlignment = Alignment.CenterVertically) {
            Row(Modifier.weight(1f).horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                for (s in all) Chip(stringResource(when (s) {
                    Source.SPOTIFY -> R.string.nav_source_spotify; Source.YTM -> R.string.nav_source_ytm; Source.LOCAL -> R.string.nav_source_local
                }), s == now) { pick(s) }
            }
            if (again == null) return@Row
            Box(Modifier.padding(start = 8.dp).testTag(TAG_AGAIN)) {
                if (LocalPageW.current >= WORDS_DP) RefreshChip(again)
                else {
                    val look = LocalLook.current
                    val name = stringResource(R.string.exp_refresh)
                    Box(Modifier.size(30.dp).semantics { contentDescription = name }.pressable(Press.BUTTON, again).background(look.chip, SquircleShape), contentAlignment = Alignment.Center) {
                        Icon(BIcon.REPEAT, look.accent, Modifier.size(16.dp), size = 14f)
                    }
                }
            }
        }
    }
}
