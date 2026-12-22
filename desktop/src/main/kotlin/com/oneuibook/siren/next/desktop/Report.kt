package com.oneuibook.siren.next.desktop

/** What the user said they heard; the numbers cannot. */
enum class Heard(val label: String) { WELL("잘 들림"), BROKEN("끊기거나 이상함"), NOTHING("안 들림") }

/** The text the user copies back. No account name, song, Client ID or token. */
object Report {
    fun text(p: Probe): String = buildString {
        appendLine("Siren PC 시험 ${p.version} 결과")
        appendLine("PC: ${p.system}")
        appendLine("코어: ${p.core ?: "안 뜸 (${p.coreError})"}")
        appendLine("창: ${p.renderer.ifEmpty { "?" }}, ${p.fps?.let { "$it fps" } ?: "잰 값 없음"}, 배율 ${p.scale}")
        appendLine()
        val s = p.sound.stats
        appendLine("[소리] ${p.soundHeard?.label ?: "답 없음"}")
        if (s != null) {
            appendLine("출력 ${p.sound.devices.joinToString(" → ")} (${s.mixRate} Hz ${s.mixChannels}ch, 한 번에 ${s.burstFrames})")
            appendLine("첫 소리 ${s.firstSoundMs?.let { "%.0f ms".format(it) } ?: "없음"}, 끊김 ${s.gaps}, 출력 다시 엶 ${p.sound.reopened}")
        }
        p.sound.error?.let { appendLine("오류 $it") }
        appendLine()
        val w = p.spotify
        appendLine("[Spotify] ${p.spotifyHeard?.label ?: "답 없음"}")
        appendLine("WebView2 ${w.engine ?: "없음"}, Widevine ${w.widevine ?: "?"}${w.widevineAfterS?.let { " (${it}초)" }.orEmpty()}, PlayReady ${w.playReady ?: "?"}")
        appendLine("단계 ${w.step}, 시작 ${w.startMs?.let { "$it ms" } ?: "없음"}, 위치 ${w.positionMs / 1000}초, 엔진이 본 소리 ${w.sounding ?: "?"}")
        appendLine("숨은 창 ${w.visibility.ifEmpty { "?" }}, 가장 오래 멈춘 시간 ${w.longestPauseMs} ms")
        if (w.errors.isNotEmpty()) appendLine("오류 " + w.errors.takeLast(8).joinToString(" | "))
    }.trimEnd()
}
