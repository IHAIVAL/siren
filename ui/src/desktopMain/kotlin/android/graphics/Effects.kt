package android.graphics

import org.jetbrains.skia.FilterTileMode
import org.jetbrains.skia.ImageFilter

/** Android's RenderEffect: Skia's picture filters, which is what Android's own are. */
class RenderEffect private constructor(internal val filter: ImageFilter) {
    companion object {
        fun createBlurEffect(x: Float, y: Float, edge: Shader.TileMode): RenderEffect =
            RenderEffect(ImageFilter.makeBlur(sigma(x), sigma(y), if (edge == Shader.TileMode.DECAL) FilterTileMode.DECAL else FilterTileMode.CLAMP))
        fun createBlurEffect(x: Float, y: Float, input: RenderEffect, edge: Shader.TileMode): RenderEffect =
            RenderEffect(ImageFilter.makeBlur(sigma(x), sigma(y), if (edge == Shader.TileMode.DECAL) FilterTileMode.DECAL else FilterTileMode.CLAMP, input.filter))
        fun createOffsetEffect(x: Float, y: Float): RenderEffect = RenderEffect(ImageFilter.makeOffset(x, y, null, null))
        fun createOffsetEffect(x: Float, y: Float, input: RenderEffect): RenderEffect = RenderEffect(ImageFilter.makeOffset(x, y, input.filter, null))
        fun createColorFilterEffect(f: ColorFilter): RenderEffect = RenderEffect(ImageFilter.makeColorFilter(f.skia, null, null))
        fun createColorFilterEffect(f: ColorFilter, input: RenderEffect): RenderEffect = RenderEffect(ImageFilter.makeColorFilter(f.skia, input.filter, null))
        fun createBlendModeEffect(dst: RenderEffect, src: RenderEffect, mode: BlendMode): RenderEffect =
            RenderEffect(ImageFilter.makeBlend(mode.skia, dst.filter, src.filter, null))

        /** A blur's reach as Android turns it into Skia's sigma. */
        private fun sigma(r: Float): Float = if (r > 0f) 0.57735f * r + 0.5f else 0f
    }
}

/** Android's RuntimeShader: a small program for each pixel, in the same language Skia has. */
class RuntimeShader(code: String) {
    private val effect = org.jetbrains.skia.RuntimeEffect.makeForShader(code)
    private val values = LinkedHashMap<String, FloatArray>()
    fun setFloatUniform(name: String, a: Float) { values[name] = floatArrayOf(a) }
    fun setFloatUniform(name: String, a: Float, b: Float) { values[name] = floatArrayOf(a, b) }
    fun setFloatUniform(name: String, a: Float, b: Float, c: Float, d: Float) { values[name] = floatArrayOf(a, b, c, d) }

    /** As it stands now. */
    internal fun make(): org.jetbrains.skia.Shader = org.jetbrains.skia.RuntimeShaderBuilder(effect).run {
        for ((k, v) in values) when (v.size) { 1 -> uniform(k, v[0]); 2 -> uniform(k, v[0], v[1]); else -> uniform(k, v[0], v[1], v[2], v[3]) }
        makeShader()
    }
}
