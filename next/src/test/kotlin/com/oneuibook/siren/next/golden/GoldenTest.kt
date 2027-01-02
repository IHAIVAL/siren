package com.oneuibook.siren.next.golden

import org.junit.Assert.assertEquals
import org.junit.BeforeClass
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

/**
 * The Kotlin code still answers as `golden/` says (user 12-22: a fixed bug must not come back with the move to Rust). A
 * failure names the case, what was written down and what the code answers now. A wanted change of behaviour is written
 * down anew with GOLDEN_RECORD=1 (golden/README.md); a file that only the code's rewrite would change is a bug of the rewrite.
 */
@RunWith(ParameterizedRobolectricTestRunner::class)
@Config(sdk = [34])
class GoldenTest(private val topic: String) {
    @Test fun answersAsWrittenDown() {
        val wrong = Golden.check(topics.getValue(topic))
        assertEquals("$topic: ${wrong.size} differ\n" + wrong.take(5).joinToString("\n"), 0, wrong.size)
    }

    companion object {
        @JvmStatic @BeforeClass fun everyTopicHasItsFile() {
            assertEquals("topics without a file", emptyList<String>(), topics.keys.filter { !File(Golden.dir, "$it.json").isFile })
        }

        internal val topics: Map<String, Topic> = (matchTopics + lyricsTopics + pageTopics + playTopics + spotifyTopic + routerTopic + linkTopics + linkTalkTopics + syncTopics + audioTopics + sourcesTopics).associateBy { it.path }

        /** Asked only inside the core: its own tests read these (tests/golden.rs of core/siren-play, siren-sync, siren-sources and siren-match). */
        private val inTheCore = setOf("sync/playlist-merge", "sync/lyric-link-merge", "play/local-saved", "play/focus", "play/list-fallback", "play/mixed-queue", "play/mixed-saved",
            "play/stand-in-place", "sources/ytm-stream-pick", "match/plain-official", "match/plain-video")

        /** Every other file there is (but those of SearchQualityTest): one without its topic here fails, so that none lies unread. */
        @JvmStatic @ParameterizedRobolectricTestRunner.Parameters(name = "{0}")
        fun files(): List<Array<Any>> = Golden.dir.walkTopDown().filter { it.extension == "json" }
            .map { it.relativeTo(Golden.dir).path.removeSuffix(".json").replace(File.separatorChar, '/') }.filter { it !in inTheCore && !it.startsWith("search-quality/") }.sorted().map { arrayOf<Any>(it) }.toList()
    }
}
