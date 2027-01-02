package com.oneuibook.siren.next.layout

/**
 * Settings > 하단바 > PC 보기 (user 2027-01-02 15:24 KST "cider처럼 pc보기를 끄기 오토 강제로 설정할수 있게 하자고"): whether the library's column ([LibraryColumn])
 * and the row that plays along the foot ([com.oneuibook.siren.next.ui.PlayBar]) take the place of the tabs. Which windows that is under each: [LibraryColumn.has].
 * It took the place of the switch that only a foldable had (user 12-28 14:10 KST "활성화는 토글로").
 */
enum class PcView(/** What is kept of it. */ val key: String) {
    /** In no window: the tabs and the ordinary player. */
    OFF("off"),
    /** By the window's size alone: on its side from 840dp, and from 1200dp. */
    AUTO("auto"),
    /** Wherever it fits ([LibraryColumn.LEAST_W]): a foldable's inner screen and a tablet, however they are held. */
    ALWAYS("always");

    companion object {
        fun of(key: String?): PcView? = entries.firstOrNull { it.key == key }

        /**
         * What it is for a user who had the app before there was this setting and has chosen nothing since, on a display of these sides, dp: what they had. That was
         * never on a foldable's inner screen (whoever had its switch on has [AUTO]: [com.oneuibook.siren.next.settings.Looks.load]) and by the window on any other.
         */
        fun before(displayLong: Float, displayShort: Float): PcView =
            if (displayLong / displayShort < WindowKind.NEAR_SQUARE_MAX && displayLong < SplitShare.THIRDS_MIN_W) OFF else AUTO
    }
}
