package com.oneuibook.prism

/**
 * Design tokens for the screens that are not the player (docs/DESIGN_PLAN.md D0): shapes from One UI where One UI has a
 * value, Material 3 Expressive where it does not, M3E springs, and the frosted-glass levels.
 *
 * Sources (read 2026-12-01):
 * - One UI: the SESL open-source port tribalfs/sesl-androidx (Apache 2.0), `appcompat/res/values/dimens.xml` and the
 *   switch drawables. Values only; no code or images copied.
 * - M3E: androidx compose material3 `tokens/ShapeTokens.kt`, `ExpressiveMotionTokens.kt`, `StandardMotionTokens.kt`
 *   (generated token version 41.1.19).
 */
object Design {
    // ---- shapes (dp) ----

    /** One UI 8.5 floating components (bottom tab bar, music bar, header pill): `sesl_figma_floating_component_background_radius` 999dp = a full capsule. */
    const val FLOATING_R_DP = 999f
    /** One UI cards, dialogs and popup menus: `sesl_rounded_corner_radius`, `sesl_dialog_background_corner_radius`, `sesl_menu_popup_corner_radius`. */
    const val CARD_R_DP = 26f
    /** One UI buttons: `sesl_button_corner_radius` (small: `sesl_button_small_corner_radius`). */
    const val BUTTON_R_DP = 18f
    const val BUTTON_SMALL_R_DP = 16f

    /** M3E shape scale, for shapes One UI has no value for. */
    const val M3_XS = 4f
    const val M3_S = 8f
    const val M3_M = 12f
    const val M3_L = 16f
    const val M3_L_INC = 20f
    const val M3_XL = 28f
    const val M3_XL_INC = 32f
    const val M3_XXL = 48f

    /** Corner radius (px) of a floating capsule of height [hPx]: half the height, as One UI's 999dp clamps to. */
    @JvmStatic
    fun capsuleR(hPx: Float): Float = Math.min(hPx / 2f, Ui.dpf(FLOATING_R_DP))

    /**
     * Radius (px) of a shape nested inside a rounded container: the container's radius minus the gap, so both curves keep
     * one centre (concentric), never below [minPx].
     */
    @JvmStatic
    fun nestedR(outerPx: Float, gapPx: Float, minPx: Float): Float = Math.max(minPx, outerPx - gapPx)

    // ---- One UI switch (sesl_switch_track_* / sesl_switch_thumb_*) ----

    const val SWITCH_TRACK_W_DP = 32f
    const val SWITCH_TRACK_H_DP = 20f
    const val SWITCH_THUMB_DP = 20f
    const val SWITCH_THUMB_FILL_DP = 16f

    /** One UI hairline around a floating surface (`sesl_search_plate_bottom_stroke`). */
    const val HAIRLINE_DP = 0.5f

    // ---- motion: M3E springs (stiffness, damping ratio); made with Ui.spring ----

    /** Expressive spatial: things that move or change size; damping below 1 gives the small M3E overshoot. */
    @JvmField val SPATIAL_FAST = floatArrayOf(800f, 0.6f)
    @JvmField val SPATIAL = floatArrayOf(380f, 0.8f)
    @JvmField val SPATIAL_SLOW = floatArrayOf(200f, 0.8f)
    /** Standard spatial: no visible bounce (presses, small utility moves). */
    @JvmField val STD_SPATIAL_FAST = floatArrayOf(1400f, 0.9f)
    @JvmField val STD_SPATIAL = floatArrayOf(700f, 0.9f)
    /** Effects (alpha, colour): never bounce. */
    @JvmField val EFFECTS_FAST = floatArrayOf(3800f, 1f)
    @JvmField val EFFECTS = floatArrayOf(1600f, 1f)

    // ---- frosted glass ----

    /**
     * Opacity of a glass surface drawn without blur (software canvas, glass off, battery saver), by level: One UI's
     * `sesl_figma_non_blur_bg_alpha_sm/md/lg/xl`.
     */
    const val NON_BLUR_SM = 0.88f
    const val NON_BLUR_MD = 0.92f
    const val NON_BLUR_LG = 0.96f
    const val NON_BLUR_XL = 0.98f

    /**
     * The blur runs on a copy of the backdrop this many times smaller on each side (then is scaled back up with
     * filtering): a 22dp+ blur loses nothing visible, and the GPU fills 1/16 of the pixels for every glass surface.
     */
    const val BLUR_DOWNSAMPLE = 4f
}
