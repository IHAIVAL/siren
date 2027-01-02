package com.mocharealm.accompanist.lyrics.ui.composable.lyrics

import com.mocharealm.accompanist.lyrics.ui.internal.layout.lyricsAutoScroll
import com.mocharealm.accompanist.lyrics.ui.internal.layout.settledHeight
import com.mocharealm.accompanist.lyrics.ui.internal.rendering.PreparedLineText
import com.mocharealm.accompanist.lyrics.ui.internal.rendering.LyricsTexturePrefetch
import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.layout
import androidx.compose.ui.draw.clipToBounds
import com.mocharealm.accompanist.lyrics.ui.internal.effects.lyricsViewportEffects
import com.mocharealm.accompanist.lyrics.ui.internal.effects.LyricsCaptionTransitions
import com.mocharealm.accompanist.lyrics.ui.internal.effects.LocalLyricsCaptionTransitions
import kotlinx.coroutines.flow.first
import androidx.compose.ui.graphics.*
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextMotion
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mocharealm.accompanist.lyrics.core.model.ISyncedLine
import com.mocharealm.accompanist.lyrics.core.model.SyncedLyrics
import com.mocharealm.accompanist.lyrics.core.model.karaoke.KaraokeAlignment
import com.mocharealm.accompanist.lyrics.core.model.karaoke.KaraokeLine
import com.mocharealm.accompanist.lyrics.core.model.synced.SyncedLine
import com.mocharealm.accompanist.lyrics.ui.composable.list.*
import com.mocharealm.accompanist.lyrics.ui.internal.layout.LyricsLazyColumn
import com.mocharealm.accompanist.lyrics.ui.internal.scene.rememberLyricsScene
import com.mocharealm.accompanist.lyrics.ui.profile.DefaultLyricsProfiles
import com.mocharealm.accompanist.lyrics.ui.profile.LyricsProfile
import com.mocharealm.accompanist.lyrics.ui.internal.scene.LyricsLayoutRequest
import com.mocharealm.accompanist.lyrics.ui.internal.text.isRtl

/**
 * Prepares a complete scene when content, profiles, typography or available width changes. Playback
 * writes only to the timeline and active row clocks; lazy items never measure karaoke text. Custom
 * profiles precede the defaults (first match wins).
 *
 * @param currentPosition Playback position in milliseconds. The provider must read Compose state
 * that changes with playback; plain player getters do not notify the timeline or request redraws.
 */
@Composable
fun KaraokeLyricsView(
    listState: LyricsLazyListState,
    lyrics: SyncedLyrics,
    currentPosition: () -> Int,
    onLineClicked: (ISyncedLine) -> Unit,
    onLinePressed: (ISyncedLine) -> Unit,
    modifier: Modifier = Modifier,
    normalLineTextStyle: TextStyle =
        TextStyle.Default.copy(
            fontSize = 34.sp,
            lineHeight = TextUnit.Unspecified,
            fontWeight = FontWeight.Bold,
            textMotion = TextMotion.Animated,
        ),
    translationTextStyle: TextStyle =
        TextStyle.Default.copy(
            fontSize = 18.sp,
            lineHeight = TextUnit.Unspecified,
            fontWeight = FontWeight.Bold,
            textMotion = TextMotion.Animated,
        ),
    accompanimentLineTextStyle: TextStyle =
        TextStyle.Default.copy(
            fontSize = 22.sp,
            lineHeight = TextUnit.Unspecified,
            fontWeight = FontWeight.Bold,
            textMotion = TextMotion.Animated,
        ),
    textColor: Color = Color.White,
    breathingDotsDefaults: KaraokeBreathingDotsDefaults = KaraokeBreathingDotsDefaults(),
    phoneticTextStyle: TextStyle =
        normalLineTextStyle.copy(
            fontSize = 18.sp,
            lineHeight = TextUnit.Unspecified,
            fontWeight = FontWeight.SemiBold,
            textMotion = TextMotion.Static,
        ),
    blendMode: BlendMode = BlendMode.Plus,
    useBlurEffect: Boolean = true,
    showTranslation: Boolean = true,
    showPhonetic: Boolean = true,
    anchor: LyricsAnchor = LyricsAnchor.Fixed(64.dp),
    topFade: LyricsFade = LyricsFade.ToAnchor(16.dp),
    bottomFade: LyricsFade = LyricsFade.Fraction(0.5f),
    keepAliveZone: Dp = 100.dp,
    blurDelta: Float = 3f,
    showDebugRectangles: Boolean = false,
    renderProfiles: List<LyricsProfile> = DefaultLyricsProfiles,
    itemSpacing: Dp = 16.dp,
    scrollAnimationSpec: AnimationSpec<Float> = tween(650, easing = FastOutSlowInEasing),
    autoScrollResumeDelayMillis: Long = 2500,
    scrollChain: LyricsScrollChain? = LyricsScrollChain(),
    header: (@Composable () -> Unit)? = null,
    footer: (@Composable () -> Unit)? = null,
    // (Siren, b68 item 13 K3: the lines end at this line from the view's top, fading over footFade above it, in the
    // viewport's one layer; null: they run to the view's foot, as published)
    footEdge: (() -> Dp)? = null,
    footFade: Dp = 0.dp,
    // (Siren 3.15.0: the page is kept but not shown: the lines stand at the sung one, moving with it at once, and the
    // pictures round it are made as the song goes on; shown again, it goes on from there. False: as published, but for a
    // new list's first place, which is the sung line's)
    standing: Boolean = false,
    // (Siren: how strongly the view is shown, read as it is drawn, on the viewport's one layer; null: whole, as published)
    strength: (() -> Float)? = null,
    // (Siren: what a line that is not sung now has of its strength)
    inactiveAlpha: Float = 0.4f,
) {
    val currentProvider by rememberUpdatedState(currentPosition)
    val timeProvider = remember { { currentProvider() } }
    val measurer = rememberTextMeasurer(cacheSize = 0)
    val density = LocalDensity.current
    val direction = LocalLayoutDirection.current
    val profiles =
        remember(renderProfiles) {
            renderProfiles + DefaultLyricsProfiles.filter { it !in renderProfiles }
        }
    BoxWithConstraints(modifier.clipToBounds()) {
        val anchorOffset = when (anchor) {
            is LyricsAnchor.Fixed -> anchor.offset.coerceAtMost(maxHeight)
            is LyricsAnchor.Fraction -> maxHeight * anchor.fraction
            is LyricsAnchor.Moving -> 0.dp
        }
        val padding = if (anchor is LyricsAnchor.Moving) remember(anchor, maxHeight, keepAliveZone) { MovingPadding(anchor.offset, maxHeight, maxHeight + keepAliveZone) }
            else PaddingValues(top = anchorOffset, bottom = maxHeight + keepAliveZone)
        val width = with(density) { (maxWidth - 32.dp).toPx() }.coerceAtLeast(1f)
        // (Siren 2.7.0: a scene replacing the one on screen (another size or width, same lyrics) first makes the rasters
        // of the lines from the first one shown down to the view's foot, as the texture warm-up would, so the lines
        // change in one frame instead of going blank and coming back one a frame)
        val viewPx = with(density) { (maxHeight + keepAliveZone).toPx() }
        val gapPx = with(density) { itemSpacing.toPx() }
        val phoneticNow by rememberUpdatedState(showPhonetic)
        val scene = rememberLyricsScene(
            LyricsLayoutRequest(
                lyrics, profiles, measurer, normalLineTextStyle, accompanimentLineTextStyle,
                phoneticTextStyle, width, density, direction, translationTextStyle,
            ),
            textColor,
            timeProvider,
            warmUp = { next -> warmShownLines(next, listState.firstVisibleItemIndex, viewPx, gapPx, phoneticNow) },
        ) ?: return@BoxWithConstraints
        val timeline = scene.timeline
        remember(listState) { if (listState.fresh) listState.standing = true }
        if (standing && !listState.standing) listState.standing = true
        // A single main-vocal row, excluding phonetics, translation and nested vocals.
        // Reuse prepared metrics so font size, line height and font scale stay consistent.
        val breathingLineHeight = remember(scene.lyrics, density) {
            val height = scene.lyrics.lines.asSequence()
                .filterNotNull()
                .filter { it.source is KaraokeLine.MainKaraokeLine }
                .flatMap { it.rows.asSequence() }
                .map { it.height - it.phoneticHeight }
                .maxOrNull()
            if (height == null) 40.dp else with(density) { height.toDp() }
        }
        val captionTransitions = remember(timeline, listState) { LyricsCaptionTransitions() }
        LaunchedEffect(timeline, listState, showTranslation, showPhonetic) {
            // Subcomposed captions start their transitions during the next measure.
            withFrameNanos { }
            snapshotFlow { captionTransitions.idle }.first { it }
            listState.finishCaptionContentChange()
        }
        val previousCaptions =
            remember(timeline, listState) { booleanArrayOf(showTranslation, showPhonetic) }
        SideEffect {
            if (previousCaptions[0] != showTranslation || previousCaptions[1] != showPhonetic) {
                listState.preserveFollowAnchorForContentChange()
                previousCaptions[0] = showTranslation
                previousCaptions[1] = showPhonetic
            }
        }
        val focus by timeline.focus
        val mapping = scene.items
        val sourceIndices = mapping.sourceIndices
        val translationShown = rememberUpdatedState(showTranslation)
        val phoneticShown = rememberUpdatedState(showPhonetic)
        LyricsTexturePrefetch(
            mapping.lines,
            scene.resources,
            timeline.state,
            listState,
            showPhonetic,
        ) {
            mapping.itemIndex(timeline.focus.value.firstIndex)
        }
        SideEffect {
            listState.setInterludeItem(focus.activeInterludeIndex?.let(mapping::itemIndex) ?: -1)
            listState.sungItem = { mapping.itemIndex(timeline.focus.value.firstIndex) }
            scene.resources.hidden = standing
        }
        LaunchedEffect(listState, timeline, standing) {
            if (standing) {
                // (a drag or a follow under way ends; what is not placed is not measured by itself as its state changes)
                listState.isManualScrolling = false
                // (made hidden: not while the composition it comes with is still being put in place, which measuring now
                // would run into; where effects start at once that ended the whole screen's composition)
                withFrameNanos { }
                snapshotFlow { listState.sungItem() to listState.isScrollInProgress }.collect { listState.remeasurement?.forceRemeasure() }
            } else if (listState.standing) {
                // (on screen: the time has reached the lines, and the sung one its place, before they follow again)
                snapshotFlow { listState.ready }.first { it }
                repeat(2) { withFrameNanos { } }
                listState.standing = false
            }
        }
        val listItems =
            remember(scene.lyrics, timeline, mapping) {
                sourceIndices.map { index ->
                    val line = scene.lyrics.lines[index]
                    LyricsListItem(
                        key = "${lyrics.lines[index].start}-${lyrics.lines[index].end}-$index",
                        preserveAnchorOnHeightChange = false,
                        settledHeightPx =
                            line?.let { prepared ->
                                {
                                    prepared
                                        .settledHeight(
                                            timeline.state,
                                            translationShown.value,
                                            phoneticShown.value,
                                            density.density,
                                            index in timeline.focus.value.allIndices,
                                        )
                                        .toInt()
                                }
                            },
                        // Follow the aggregate's top, including any leading accompaniment.
                        // Offsetting by `before` would scroll those vocals above the anchor.
                        estimatedHeightPx =
                            ((line?.height ?: 0f) +
                                    (if (line?.translation != null || line?.phonetic != null)
                                        8f * density.density
                                    else 0f) +
                                    (line?.translation?.size?.height ?: 0) +
                                    (line?.phonetic?.size?.height ?: 0) +
                                    // (Siren, duet: the background vocals are always there)
                                    (line?.after?.sumOf { it.settledHeight(timeline.state, showTranslation, showPhonetic, density.density, nested = true).toDouble() } ?: 0.0).toFloat())
                                .toInt(),
                    )
                }
            }
        val followModifier =
            lyricsAutoScroll(
                listState,
                targetIndex = {
                    mapping.itemIndex(timeline.focus.value.firstIndex)
                },
                animationSpec = scrollAnimationSpec,
                resumeDelayMillis = autoScrollResumeDelayMillis,
                focusEndIndex = {
                    mapping.itemIndex(
                        timeline.focus.value.allIndices.lastOrNull()
                            ?: timeline.focus.value.firstIndex
                    )
                },
                playbackPosition = timeProvider,
            )
        // One shared animation, sampled only by graphics layers; no per-frame item recomposition.
        val focusBlurFactor =
            animateFloatAsState(
                targetValue = if (listState.isManualScrolling) 0f else 1f,
                animationSpec = tween(if (listState.isManualScrolling) 100 else 300),
                label = "manualScrollFocusBlur",
            )
        CompositionLocalProvider(LocalLyricsCaptionTransitions provides captionTransitions) {
            LyricsLazyColumn(
                items = listItems,
                state = listState,
                itemSpacing = itemSpacing,
                scrollChain = scrollChain,
                beyondBounds = keepAliveZone,
                contentPadding = padding,
                modifier =
                    Modifier.fillMaxSize()
                        .then(followModifier)
                        .lyricsViewportEffects(topFade, bottomFade, anchorOffset, blendMode, footEdge, footFade, strength),
            ) { itemIndex ->
                val index = sourceIndices[itemIndex]
                val line = lyrics.lines[index]
                val prepared = scene.lyrics.lines[index]
                val focused = index in focus.allIndices
                val distance =
                    maxOf(
                        0,
                        (focus.allIndices.firstOrNull() ?: focus.firstIndex) - index,
                        index - (focus.allIndices.lastOrNull() ?: focus.firstIndex),
                    )
                val blur by
                animateFloatAsState(if (useBlurEffect) distance * blurDelta else 0f, tween(300))
                Column {
                    // (Siren) a line drawn above the first lyric item, taking no room: the list's measures,
                    // focus and follow stay as they are
                    if (itemIndex == 0 && header != null) OutsideItem(above = true, gap = 14.dp) { header() }
                    if (index == 0 && focus.activeIntro)
                        KaraokeBreathingDots(
                            alignment =
                                if (prepared?.rightAligned == true)
                                    KaraokeAlignment
                                        .End
                                else
                                    KaraokeAlignment
                                        .Start,
                            startTimeMs = 0,
                            endTimeMs = timeline.introEnd,
                            currentTimeProvider = timeProvider,
                            defaults = breathingDotsDefaults,
                            trailingSpacing = itemSpacing,
                            lineHeight = breathingLineHeight,
                        )
                    if (focus.activeInterludeIndex == index && index > 0)
                        KaraokeBreathingDots(
                            alignment =
                                if (prepared?.rightAligned == true)
                                    KaraokeAlignment
                                        .End
                                else
                                    KaraokeAlignment
                                        .Start,
                            startTimeMs = timeline.interludeStarts[index],
                            endTimeMs = timeline.interludeEnds[index],
                            currentTimeProvider = timeProvider,
                            defaults = breathingDotsDefaults,
                            trailingSpacing = itemSpacing,
                            lineHeight = breathingLineHeight,
                        )
                    if (prepared !in scene.lyrics.embeddedLines)
                        LyricsLineItem(
                            inactiveAlpha = inactiveAlpha,
                            isFocused = focused,
                            isRightAligned =
                                prepared?.rightAligned
                                    ?: ((line as? SyncedLine)?.content?.isRtl() == true),
                            onLineClicked = {
                                listState.resumeAutoScroll(line.start, itemIndex)
                                onLineClicked(line)
                            },
                            onLinePressed = { onLinePressed(line) },
                            blurRadius = { blur * focusBlurFactor.value },
                            name = remember(line) { said(line) },
                        ) {
                            if (prepared != null)
                                PreparedLineText(
                                    prepared,
                                    timeline.state,
                                    scene.resources,
                                    currentTimeProvider = timeProvider,
                                    verticalPadding = 0.dp,
                                    modifier =
                                        if (line is KaraokeLine.AccompanimentKaraokeLine)
                                            Modifier.padding(horizontal = 16.dp)
                                        else Modifier,
                                    showTranslation = showTranslation,
                                    showPhonetic = showPhonetic,
                                    showDebugRectangles = showDebugRectangles,
                                )
                        }
                    // (Siren) the same under the last lyric item
                    if (itemIndex == sourceIndices.lastIndex && footer != null) OutsideItem(above = false, gap = 14.dp) { footer() }
                }
            }
        }
    }
}

/**
 * (Siren) [content] laid out at the item's width, 16dp in as the lines are, and placed [gap] above its top ([above]) or
 * below its bottom, taking no height in the item: the list's heights, focus and follow are not changed by it.
 */
@Composable
private fun OutsideItem(above: Boolean, gap: androidx.compose.ui.unit.Dp, content: @Composable () -> Unit) {
    androidx.compose.foundation.layout.Box(
        Modifier.layout { m, c ->
            val p = m.measure(c.copy(minHeight = 0, maxHeight = androidx.compose.ui.unit.Constraints.Infinity))
            val g = gap.roundToPx()
            layout(c.maxWidth, 0) { p.place(0, if (above) -p.height - g else g) }
        }
    ) { androidx.compose.foundation.layout.Box(Modifier.padding(horizontal = 16.dp)) { content() } }
}

/**
 * (Siren 2.7.0) Makes the rasters of [next]'s lines that the view will show: from item [first] (the first one shown now;
 * the same lyrics keep their items) until their heights pass [viewPx], each with its leading and trailing vocals that
 * show, in the form the page draws ([phonetic]), and the two above it (smaller lines fit more over the sung one). Kept as the texture warm-up's window, so none goes before it is drawn.
 */
internal suspend fun warmShownLines(
    next: com.mocharealm.accompanist.lyrics.ui.internal.scene.LyricsScene, first: Int, viewPx: Float, gapPx: Float, phonetic: Boolean,
) {
    val lines = next.items.lines
    if (lines.isEmpty()) return
    val out = ArrayList<com.mocharealm.accompanist.lyrics.ui.preparation.PreparedLine>()
    fun add(line: com.mocharealm.accompanist.lyrics.ui.preparation.PreparedLine) {
        if (!next.timeline.state.line(line).visible.value) return
        line.before.forEach { add(it) }
        out += line.variant(phonetic)
        line.after.forEach { add(it) }
    }
    // (two lines over the first shown: smaller lines let more of them in above the sung one)
    var i = (first - 2).coerceIn(0, lines.lastIndex)
    var h = 0f
    while (i <= lines.lastIndex && h < viewPx) {
        lines[i]?.let { add(it); h += it.height + gapPx }
        i++
    }
    next.resources.warm(out)
    for (line in out) next.resources.prepareRaster(line)
}

/** (Siren) The list's padding for a [LyricsAnchor.Moving]: [top], no more than [most], read by the list as it measures. */
private class MovingPadding(private val top: () -> Dp, private val most: Dp, private val bottom: Dp) : PaddingValues {
    override fun calculateTopPadding() = top().coerceAtMost(most)
    override fun calculateBottomPadding() = bottom
    override fun calculateLeftPadding(layoutDirection: LayoutDirection) = 0.dp
    override fun calculateRightPadding(layoutDirection: LayoutDirection) = 0.dp
}

/** (Siren) A line as it is read aloud. */
private fun said(line: ISyncedLine): String = when (line) {
    is KaraokeLine -> line.syllables.joinToString("") { it.content }.trim()
    is SyncedLine -> line.content
    else -> ""
}
