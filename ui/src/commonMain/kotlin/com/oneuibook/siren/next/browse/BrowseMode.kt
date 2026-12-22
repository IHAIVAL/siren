package com.oneuibook.siren.next.browse

import com.oneuibook.siren.next.state.Source

/**
 * What the pages show (docs/UNIFIED_MODE_PLAN.md U4, user card 12-13 "계정 팝업 토글에 통합 칸 추가"): every source as one,
 * or one source as before. The account popup's places, in its order.
 *
 * In [UNIFIED] the library is the sources' together; what has no page of its own for that yet (home, explore) is that of
 * [BrowseModel.source], the streaming source shown last.
 */
enum class BrowseMode(val source: Source?) {
    UNIFIED(null), LOCAL(Source.LOCAL), SPOTIFY(Source.SPOTIFY), YTM(Source.YTM);

    companion object {
        fun of(source: Source): BrowseMode = entries.first { it.source == source }
    }
}
