package com.oneuibook.prism

/**
 * Frosted-glass values (user 2026-12-01: "glass" is a frosted blur, not Apple's liquid glass).
 *
 * Source (read 2026-12-01): One UI's values from the SESL open-source port tribalfs/sesl-androidx (Apache 2.0),
 * `appcompat/res/values/dimens.xml`. Values only; no code or images copied.
 */
object Design {
    /**
     * Opacity of a glass surface drawn without blur (software canvas, battery saver), by level: One UI's
     * `sesl_figma_non_blur_bg_alpha_sm/md/lg/xl`.
     */
    const val NON_BLUR_SM = 0.88f
    const val NON_BLUR_MD = 0.92f
    const val NON_BLUR_LG = 0.96f
    const val NON_BLUR_XL = 0.98f

    /** One UI hairline around a floating surface (`sesl_search_plate_bottom_stroke`). */
    const val HAIRLINE_DP = 0.5f

    /**
     * The blur runs on a copy of the backdrop this many times smaller on each side (then is scaled back up with
     * filtering): a 22dp+ blur loses nothing visible, and the GPU fills 1/16 of the pixels for every glass surface.
     */
    const val BLUR_DOWNSAMPLE = 4f
}
