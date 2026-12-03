// Vendored from https://github.com/dokar3/amlv (commit f2d9f27, Apache License 2.0, see LICENSE in this folder).
// Siren 2026-12-03: kept as a trial lyrics view (Settings > Debug); changes are marked "Siren:".
package com.dokar.amlv.parser

import com.dokar.amlv.Lyrics

interface LyricsParser {
    fun parse(input: String): Lyrics?
}
