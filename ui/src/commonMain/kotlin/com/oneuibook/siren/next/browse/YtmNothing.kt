package com.oneuibook.siren.next.browse

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.state.Source
import com.oneuibook.siren.next.ytm.Ytm
import com.oneuibook.siren.next.ytm.YtmAuth
import com.oneuibook.siren.next.ytm.YtmFeed

/**
 * Why a page of YouTube Music's has nothing (user 12-27 "뮤직 구독 없는 계정", "그냥 암것도 안됨": every such page said
 * "nothing yet"). Told from what the answer was made of; why YouTube Music sends an account nothing it does not say, so the
 * words do not claim to know.
 */
enum class YtmNothing(val title: Int, val body: Int) {
    /** YouTube no longer takes the sign-in, and it could not be renewed. */
    LOST(R.string.ytm_lost_title, R.string.ytm_lost_body),
    /** The account was asked for, and no music came. */
    NONE(R.string.ytm_none_title, R.string.ytm_none_body),
    /** As above, with nobody signed in. */
    NONE_OUT(R.string.ytm_none_out_title, R.string.ytm_none_out_body),
    /** Something came that Siren does not know how to read. */
    UNREAD(R.string.ytm_unread_title, R.string.ytm_unread_body),
    /** An album or a list whose page has no list. */
    CLOSED(R.string.ytm_closed_title, R.string.ytm_closed_body),
    /** A list without songs. */
    EMPTY(R.string.empty, 0);

    companion object {
        /** For a feed without shelves. */
        fun ofFeed(f: YtmFeed, lost: Boolean, signedIn: Boolean = YtmAuth.signedIn): YtmNothing = when {
            lost -> LOST
            f.came > 0 -> UNREAD
            else -> none(signedIn)
        }

        /** For an album or a list without songs. */
        fun ofList(p: YtmPages.Page, lost: Boolean, signedIn: Boolean = YtmAuth.signedIn): YtmNothing = when {
            lost -> LOST
            p.greyed > 0 -> none(signedIn)
            p.rowsCame > 0 -> UNREAD
            p.listed -> EMPTY
            else -> if (signedIn) CLOSED else NONE_OUT
        }

        private fun none(signedIn: Boolean) = if (signedIn) NONE else NONE_OUT
    }
}

/** YouTube no longer takes the sign-in ([Ytm.lost]), as it changes. */
@Composable
fun ytmLost(): Boolean {
    val account by YtmAuth.account.collectAsState()
    val ended = Ytm.session?.ended?.collectAsState()?.value == true
    return ended && account != null && Ytm.lost
}

/** What can be done about it, the first one first; [retry] asks again. The account is changed on its own page: signing in over it would end the one there is. */
@Composable
fun YtmNothing.ways(m: BrowseModel, a: BrowseActions, retry: () -> Unit): List<Pair<String, () -> Unit>> {
    val again = stringResource(R.string.retry) to retry
    return when (this) {
        YtmNothing.LOST -> listOf(stringResource(R.string.ytm_lost_again) to { a.signIn(Source.YTM) })
        YtmNothing.NONE -> listOf(again, stringResource(R.string.ytm_other_account) to { m.open(Route.Settings("ytm_account")) })
        YtmNothing.NONE_OUT -> listOf(stringResource(R.string.ytm_signin) to { a.signIn(Source.YTM) })
        YtmNothing.UNREAD, YtmNothing.CLOSED -> listOf(again)
        YtmNothing.EMPTY -> emptyList()
    }
}

/** A page of YouTube Music's that has nothing says why, and what can be done. */
@Composable
fun YtmNothingCard(why: YtmNothing, m: BrowseModel, a: BrowseActions, retry: () -> Unit) {
    if (why == YtmNothing.EMPTY) { Caption(stringResource(why.title)); return }
    val ways = why.ways(m, a, retry)
    Box(Modifier.fillMaxWidth().padding(bottom = 16.dp).testTag(TAG_YTM_NOTHING), contentAlignment = Alignment.TopCenter) {
        MessageCard(if (why == YtmNothing.LOST || why == YtmNothing.NONE_OUT) BIcon.PROFILE else BIcon.INFO, stringResource(why.title), ways.first().first,
            stringResource(why.body), ways.getOrNull(1), ways.first().second)
    }
}

const val TAG_YTM_NOTHING = "ytm_nothing"
