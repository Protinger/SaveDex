package com.savedex.app.ui.components

import android.content.Context
import android.graphics.RuntimeShader
import android.os.Build
import android.provider.Settings
import androidx.annotation.RequiresApi
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.RenderEffect
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.savedex.app.ui.theme.LocalReduceMotion
import com.savedex.app.ui.theme.SaveDexColors
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Liquid glass: surfaces that float above the scene and bend it, with text that stays readable.
 *
 * A [GlassRoot] draws a background once, keeps it in a GraphicsLayer and keeps one downsampled, blurred copy of it.
 * Every [glass] element inside the root draws a crop of that copy through a small AGSL shader (rounded-rect SDF
 * lens at the rim, chromatic dispersion, saturation, readability veil, specular rim, inner shade).
 * The copy never contains an element itself, so nothing can sample its own output.
 *
 * Quality steps down on its own: API 33 lens, API 31-32 blur, otherwise a translucent gradient. Reduce motion,
 * the system high-contrast text option, a software canvas, a detached or empty layer also give the translucent fill.
 */
enum class GlassTint {
    /** Lens-dominant, light veil. Icons and big numbers only (contrast at least 3:1). */
    Clear,

    /** Default surface. Body text, contrast at least 4.5:1 with [glassContentColor]. */
    Regular,

    /** Dialogs and menus: more blur, stronger veil. */
    Thick,

    /** Primary actions: green, white text. */
    Accent,

    /** Destructive actions: red, white text. */
    Danger,

    /** Dark green glass with white text. */
    Dark,
}

enum class GlassSource {
    /** The background of the nearest [GlassRoot]. */
    Scene,

    /** Everything drawn under an overlay (screen content included). Use through [SdDialog]. */
    Beneath,
}

enum class GlassQuality { Full, Blur, Flat }

object GlassDefaults {
    val PanelCorner = 32.dp
    val CardCorner = 24.dp
    val CellCorner = 14.dp
    val PanelPadding = 20.dp

    /** Pass as the corner radius to get a capsule, whatever the size. */
    val Capsule: Dp = Dp.Infinity
}

val GlassCapsule: Dp = GlassDefaults.Capsule

/** Text and icon colour that is readable on [tint] glass. */
fun glassContentColor(tint: GlassTint): Color = when (tint) {
    GlassTint.Clear, GlassTint.Regular, GlassTint.Thick -> SaveDexColors.Ink
    GlassTint.Accent, GlassTint.Danger, GlassTint.Dark -> Color.White
}

internal class GlassSpec(
    val veil: Color,
    /** Veil opacity where text sits (more than [rimDp] from the edge). */
    val alpha: Float,
    /** Veil opacity at the very edge, where the lens shows the backdrop. */
    val edgeAlpha: Float,
    /** Opacity when there is no backdrop to sample. Enough on its own for the contrast target. */
    val flatAlpha: Float,
    /** Backdrop luminance is capped to this before the veil (dark glass only). */
    val lumCap: Float,
    val saturation: Float,
    val specular: Float,
    val shade: Float,
    val rimDp: Float,
)

private val SpecClear = GlassSpec(SaveDexColors.GlassMintClear, 0.52f, 0.06f, 0.52f, 1.00f, 1.40f, 0.55f, 0.05f, 13f)
private val SpecRegular = GlassSpec(SaveDexColors.GlassMint, 0.70f, 0.16f, 0.70f, 1.00f, 1.30f, 0.60f, 0.08f, 13f)
private val SpecThick = GlassSpec(SaveDexColors.GlassMintThick, 0.84f, 0.40f, 0.84f, 1.00f, 1.20f, 0.55f, 0.07f, 14f)
private val SpecAccent = GlassSpec(SaveDexColors.GlassAccent, 0.88f, 0.60f, 0.90f, 0.80f, 1.30f, 0.65f, 0.10f, 13f)
private val SpecDanger = GlassSpec(SaveDexColors.GlassDanger, 0.86f, 0.60f, 0.88f, 0.80f, 1.30f, 0.65f, 0.10f, 13f)
private val SpecDark = GlassSpec(SaveDexColors.GlassDark, 0.76f, 0.55f, 0.76f, 0.45f, 1.20f, 0.50f, 0.12f, 13f)

internal fun glassSpec(tint: GlassTint): GlassSpec = when (tint) {
    GlassTint.Clear -> SpecClear
    GlassTint.Regular -> SpecRegular
    GlassTint.Thick -> SpecThick
    GlassTint.Accent -> SpecAccent
    GlassTint.Danger -> SpecDanger
    GlassTint.Dark -> SpecDark
}

private const val SCENE_DOWN = 4
private const val SCENE_BLUR_SIGMA = 4f
private const val DISPERSION_DP = 2.2f

/**
 * Only the rim bends light. Deeper than four rims every rim term is under half a colour step, so the inside of a pane,
 * which is most of its pixels, takes one sample and leaves early. The scene copy is already blurred.
 */
private const val GLASS_AGSL = """
uniform shader uInput;
uniform float2 uSize;
uniform float uMargin;
uniform float uRadius;
uniform float uRim;
uniform float uDisp;
uniform float uSat;
uniform float uCap;
uniform float4 uVeil;
uniform float uVeilEdge;
uniform float uSpec;
uniform float uShade;
uniform float uLine;

half3 src(float2 q) {
    half4 s = uInput.eval(q);
    return s.rgb + half3(uVeil.rgb) * (1.0 - s.a);
}

half3 veiled(half3 col, half va) {
    const half3 lw = half3(0.2126, 0.7152, 0.0722);
    half l = dot(col, lw);
    col = half3(l) + (col - half3(l)) * half(uSat);
    l = dot(col, lw);
    col = clamp(col * min(half(1.0), half(uCap) / max(l, half(0.001))), 0.0, 1.0);
    return mix(col, half3(uVeil.rgb), va);
}

half4 main(float2 fc) {
    float2 hs = uSize * 0.5;
    float2 p = fc - (hs + uMargin);
    float2 q = abs(p) - hs + uRadius;
    float2 c = max(q, 0.0);
    float cl = length(c);
    float d = min(max(q.x, q.y), 0.0) + cl - uRadius;
    if (d >= 0.5) {
        return half4(0.0);
    }
    float inside = max(-d, 0.0);
    if (inside > uRim * 4.0) {
        return half4(veiled(src(fc), half(uVeil.a)), 1.0);
    }
    float2 s = float2(p.x < 0.0 ? -1.0 : 1.0, p.y < 0.0 ? -1.0 : 1.0);
    float2 n = cl > 0.0001 ? s * c / cl : (q.x > q.y ? float2(s.x, 0.0) : float2(0.0, s.y));
    float depth = min(inside / uRim, 1.0);

    half3 col;
    if (depth < 1.0) {
        float lens = (1.0 - depth) * (1.0 - depth);
        float2 at = fc + n * (lens * uRim * 0.95);
        float2 dv = n * (lens * uDisp);
        col = half3(src(at + dv).r, src(at).g, src(at - dv).b);
    } else {
        col = src(fc);
    }
    col = veiled(col, half(mix(uVeilEdge, uVeil.a, smoothstep(0.0, 1.0, min(inside / (uRim * 0.9), 1.0)))));

    float ndl = -n.x * 0.55 - n.y * 0.83;
    float lit = max(ndl, 0.0);
    float dark = max(-ndl, 0.0);
    float light = exp(-inside / (uRim * 0.55)) * (0.5 + 0.5 * ndl) * 0.12;
    if (inside < uLine * 8.0) {
        light += exp(-inside / uLine) * (0.30 + 0.70 * lit * lit + 0.35 * dark * dark * dark);
    }
    col += half3(light * uSpec);
    col *= half(1.0 - exp(-inside / (uRim * 0.9)) * dark * uShade);
    half mask = half(clamp(0.5 - d, 0.0, 1.0));
    return half4(clamp(col, 0.0, 1.0) * mask, mask);
}
"""

@RequiresApi(Build.VERSION_CODES.TIRAMISU)
private class GlassShaderHolder {
    private val shader = RuntimeShader(GLASS_AGSL)

    fun create(
        w: Float,
        h: Float,
        margin: Float,
        radius: Float,
        rim: Float,
        disp: Float,
        line: Float,
        spec: GlassSpec,
    ): RenderEffect {
        shader.setFloatUniform("uSize", w, h)
        shader.setFloatUniform("uMargin", margin)
        shader.setFloatUniform("uRadius", radius)
        shader.setFloatUniform("uRim", rim)
        shader.setFloatUniform("uDisp", disp)
        shader.setFloatUniform("uSat", spec.saturation)
        shader.setFloatUniform("uCap", spec.lumCap)
        shader.setFloatUniform("uVeil", spec.veil.red, spec.veil.green, spec.veil.blue, spec.alpha)
        shader.setFloatUniform("uVeilEdge", spec.edgeAlpha)
        shader.setFloatUniform("uSpec", spec.specular)
        shader.setFloatUniform("uShade", spec.shade)
        shader.setFloatUniform("uLine", line)
        return android.graphics.RenderEffect.createRuntimeShaderEffect(shader, "uInput").asComposeRenderEffect()
    }
}

/** Holds what a scene captured. Created by [GlassRoot]; elements only read from it. */
internal class GlassScene(
    val quality: GlassQuality,
    private val bgRaw: GraphicsLayer,
    private val bgBlur: GraphicsLayer,
    private val beneathRaw: GraphicsLayer,
    private val beneathBlur: GraphicsLayer,
) {
    var coords: LayoutCoordinates? = null
    var capturing = false
    var overlays = 0
    var bgReady = false
    var beneathReady = false

    private val bgBlurBlock: DrawScope.() -> Unit = {
        scale(1f / SCENE_DOWN, 1f / SCENE_DOWN, Offset.Zero) { drawLayer(bgRaw) }
    }
    private val beneathBlurBlock: DrawScope.() -> Unit = {
        scale(1f / SCENE_DOWN, 1f / SCENE_DOWN, Offset.Zero) { drawLayer(beneathRaw) }
    }

    init {
        if (quality != GlassQuality.Flat && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val blur = BlurEffect(SCENE_BLUR_SIGMA, SCENE_BLUR_SIGMA, TileMode.Clamp)
            bgBlur.renderEffect = blur
            beneathBlur.renderEffect = blur
        }
    }

    /** The blurred copy an element of [source] should draw, or null while there is none. */
    fun layerFor(source: GlassSource): GraphicsLayer? {
        if (quality == GlassQuality.Flat) return null
        val layer = when {
            source == GlassSource.Beneath && !capturing && beneathReady -> beneathBlur
            source == GlassSource.Beneath && capturing -> null
            bgReady -> bgBlur
            else -> null
        }
        return if (layer != null && !layer.isReleased) layer else null
    }

    fun drawBackground(scope: ContentDrawScope) {
        with(scope) {
            val isz = IntSize(size.width.roundToInt(), size.height.roundToInt())
            if (quality == GlassQuality.Flat || isz.width <= 0 || isz.height <= 0 || !isHardware() || bgRaw.isReleased) {
                drawContent()
                return
            }
            if (capturing) {
                if (bgReady) drawLayer(bgRaw) else drawContent()
                return
            }
            bgRaw.record(isz) { scope.drawContent() }
            drawLayer(bgRaw)
            recordBlur(this, isz, beneath = false)
            bgReady = true
        }
    }

    /** Called after the whole root has drawn: when an overlay is open, captures what is under it. */
    fun captureBeneath(scope: ContentDrawScope) {
        if (quality == GlassQuality.Flat || overlays <= 0 || capturing) return
        with(scope) {
            val isz = IntSize(size.width.roundToInt(), size.height.roundToInt())
            if (isz.width <= 0 || isz.height <= 0 || !isHardware() || beneathRaw.isReleased) return
            capturing = true
            try {
                beneathRaw.record(isz) { scope.drawContent() }
            } finally {
                capturing = false
            }
            recordBlur(this, isz, beneath = true)
            beneathReady = true
        }
    }

    private fun recordBlur(scope: DrawScope, size: IntSize, beneath: Boolean) {
        val w = (size.width + SCENE_DOWN - 1) / SCENE_DOWN
        val h = (size.height + SCENE_DOWN - 1) / SCENE_DOWN
        with(scope) {
            if (beneath) {
                beneathBlur.record(IntSize(w, h), beneathBlurBlock)
            } else {
                bgBlur.record(IntSize(w, h), bgBlurBlock)
            }
        }
    }
}

private fun DrawScope.isHardware(): Boolean = drawContext.canvas.nativeCanvas.isHardwareAccelerated

internal val LocalGlassScene = staticCompositionLocalOf<GlassScene?> { null }

private fun resolveGlassQuality(context: Context, reduceMotion: Boolean): GlassQuality {
    if (reduceMotion || Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return GlassQuality.Flat
    val highContrast = try {
        Settings.Secure.getInt(context.contentResolver, "high_text_contrast_enabled", 0) == 1
    } catch (_: Throwable) {
        false
    }
    if (highContrast) return GlassQuality.Flat
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) GlassQuality.Full else GlassQuality.Blur
}

/**
 * Draws [background], remembers it and lets every [glass] element in [content] refract it.
 * Nest freely: a root inside a root gives its own glass the inner background (a card with its own scene).
 * [content] is laid out in a Box on top of the background, which takes the size of [modifier].
 */
@Composable
fun GlassRoot(
    background: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val reduceMotion = LocalReduceMotion.current
    val context = LocalContext.current
    val quality = remember(reduceMotion, context) { resolveGlassQuality(context, reduceMotion) }
    val bgRaw = rememberGraphicsLayer()
    val bgBlur = rememberGraphicsLayer()
    val beneathRaw = rememberGraphicsLayer()
    val beneathBlur = rememberGraphicsLayer()
    val scene = remember(quality, bgRaw, bgBlur, beneathRaw, beneathBlur) {
        GlassScene(quality, bgRaw, bgBlur, beneathRaw, beneathBlur)
    }

    CompositionLocalProvider(LocalGlassScene provides scene) {
        Box(
            modifier = modifier
                .onGloballyPositioned { scene.coords = it }
                .drawWithContent {
                    drawContent()
                    scene.captureBeneath(this)
                },
        ) {
            Box(
                modifier = Modifier
                    .matchParentSize()
                    // Its own layer: a moving background records again without touching what is above it.
                    .graphicsLayer()
                    .drawWithContent { scene.drawBackground(this) },
            ) {
                background()
            }
            content()
        }
    }
}

/**
 * Marks an overlay (dialog, menu). While one is composed the root also captures what is under it, and the overlay
 * is left out of that capture. Elements inside an overlay with source [GlassSource.Beneath] refract the screen.
 */
internal fun Modifier.glassOverlay(): Modifier = composed {
    val scene = LocalGlassScene.current
    DisposableEffect(scene) {
        scene?.let { it.overlays++ }
        onDispose {
            scene?.let {
                it.overlays = (it.overlays - 1).coerceAtLeast(0)
                if (it.overlays == 0) it.beneathReady = false
            }
        }
    }
    drawWithContent {
        if (scene?.capturing != true) drawContent()
    }
}

private class GlassElement {
    val posX = mutableFloatStateOf(0f)
    val posY = mutableFloatStateOf(0f)
    val pressed = mutableStateOf(false)
    val pressX = mutableFloatStateOf(0f)
    val pressY = mutableFloatStateOf(0f)

    var coords: LayoutCoordinates? = null
    var offX = 0f
    var offY = 0f
    var down = 1f
    var source: GraphicsLayer? = null
    private var recorded: GraphicsLayer? = null
    private var recordedX = 0f
    private var recordedY = 0f
    private var recordedSize = IntSize.Zero
    private var holder: GlassShaderHolder? = null
    private var shaderFailed = false

    /**
     * True when the crop has to be recorded again. The recording only refers to the shared copy, so a scene that
     * changes behind a pane that stays put needs no work here.
     */
    fun needsRecording(size: IntSize): Boolean {
        if (recorded === source && recordedX == offX && recordedY == offY && recordedSize == size) return false
        recorded = source
        recordedX = offX
        recordedY = offY
        recordedSize = size
        return true
    }

    /** Copies the sampled crop into the element layer. Built once, so recording allocates nothing. */
    val recordBlock: DrawScope.() -> Unit = {
        val layer = source
        if (layer != null && !layer.isReleased) {
            translate(offX, offY) { scale(down, down, Offset.Zero) { drawLayer(layer) } }
        }
    }

    fun onPlaced(c: LayoutCoordinates, scene: GlassScene?) {
        coords = c
        val sc = scene?.coords ?: return
        if (!sc.isAttached || !c.isAttached) return
        val o = sc.localPositionOf(c, Offset.Zero)
        if (abs(o.x - posX.floatValue) > 0.5f) posX.floatValue = o.x
        if (abs(o.y - posY.floatValue) > 0.5f) posY.floatValue = o.y
    }

    /** Position inside the scene, read fresh so a moved parent is followed even without a callback. */
    fun refreshPosition(scene: GlassScene?): Offset {
        val sc = scene?.coords
        val c = coords
        if (sc != null && c != null && sc.isAttached && c.isAttached) {
            return sc.localPositionOf(c, Offset.Zero)
        }
        return Offset(posX.floatValue, posY.floatValue)
    }

    fun createEffect(
        w: Float,
        h: Float,
        margin: Float,
        radius: Float,
        rim: Float,
        disp: Float,
        line: Float,
        spec: GlassSpec,
    ): RenderEffect? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU || shaderFailed) return null
        return try {
            val h0 = holder ?: GlassShaderHolder().also { holder = it }
            h0.create(w, h, margin, radius, rim, disp, line, spec)
        } catch (_: Throwable) {
            shaderFailed = true
            null
        }
    }
}

private suspend fun PointerInputScope.trackPress(element: GlassElement) {
    awaitEachGesture {
        // Observe only: never consume, so the control's own click handling is untouched.
        while (true) {
            val event = awaitPointerEvent(PointerEventPass.Initial)
            val down = event.changes.firstOrNull { it.pressed }
            if (down != null) {
                element.pressX.floatValue = down.position.x
                element.pressY.floatValue = down.position.y
                element.pressed.value = true
            } else {
                element.pressed.value = false
                break
            }
        }
    }
}

private val Still: State<Float> = mutableFloatStateOf(0f)

private val PressSpec: FiniteAnimationSpec<Float> = TactileSpring

/**
 * Turns this element into liquid glass over the nearest [GlassRoot].
 *
 * @param cornerRadius corner radius, or [GlassCapsule]. Inside a panel use `concentricRadius(panel, padding)`.
 * @param interactive adds the gel response: slight scale, light blob under the finger. It only observes pointers.
 * @param focused gamepad focus; brightens the rim. Draw the focus ring separately (sdFocusRing).
 * @param enabled false: no press response.
 * @param source [GlassSource.Beneath] refracts everything under an overlay; used by dialogs and menus.
 *
 * Keep text at least 12 dp from the edge (the lens zone is more translucent) and take its colour from
 * [glassContentColor]. Do not give each cell of a long list its own glass; use [glassCell].
 */
fun Modifier.glass(
    cornerRadius: Dp = GlassDefaults.PanelCorner,
    tint: GlassTint = GlassTint.Regular,
    interactive: Boolean = false,
    focused: Boolean = false,
    enabled: Boolean = true,
    source: GlassSource = GlassSource.Scene,
): Modifier = composed {
    val scene = LocalGlassScene.current
    val reduceMotion = LocalReduceMotion.current
    val spec = glassSpec(tint)
    val element = remember { GlassElement() }
    val elementLayer = rememberGraphicsLayer()
    val live = enabled && interactive
    val animSpec: FiniteAnimationSpec<Float> = if (reduceMotion) snap() else PressSpec
    // Most panes are neither pressed nor focused in their whole life.
    val pressAnim: State<Float> = if (live) {
        animateFloatAsState(if (element.pressed.value) 1f else 0f, animSpec, label = "glass_press")
    } else {
        Still
    }
    val focusAnim: State<Float> = if (interactive || focused) {
        animateFloatAsState(if (focused && enabled) 1f else 0f, animSpec, label = "glass_focus")
    } else {
        Still
    }

    this
        .then(if (live) Modifier.pointerInput(Unit) { trackPress(element) } else Modifier)
        .then(
            if (interactive && !reduceMotion) {
                Modifier.graphicsLayer {
                    val s = 1f - 0.04f * pressAnim.value + 0.024f * focusAnim.value
                    scaleX = s
                    scaleY = s
                }
            } else {
                Modifier
            },
        )
        .onGloballyPositioned { element.onPlaced(it, scene) }
        .drawWithCache {
            val w = size.width
            val h = size.height
            val radiusPx = min(cornerRadius.toPx(), min(w, h) * 0.5f).coerceAtLeast(0f)
            // Shapes and not paths: the renderer of old versions turns a path into a picture and uploads it every time.
            val pane = Size(w, h)
            val corner = CornerRadius(radiusPx, radiusPx)
            val outline = if (scene != null && scene.quality != GlassQuality.Flat && w > 0f && h > 0f) {
                Path().apply { addRoundRect(RoundRect(0f, 0f, w, h, corner)) }
            } else {
                Path()
            }

            var margin = 0f
            var effectOk = false
            if (!elementLayer.isReleased) {
                var effect: RenderEffect? = null
                if (scene != null && scene.quality == GlassQuality.Full && w >= 2f && h >= 2f) {
                    val rim = min(spec.rimDp.dp.toPx(), min(w, h) * 0.34f).coerceAtLeast(2f)
                    val disp = DISPERSION_DP.dp.toPx()
                    margin = ceil(rim * 0.95f + disp + 2f)
                    effect = element.createEffect(w, h, margin, radiusPx, rim, disp, 1.1.dp.toPx(), spec)
                    effectOk = effect != null
                }
                elementLayer.renderEffect = effect
            }

            val flatBrush = Brush.verticalGradient(
                listOf(
                    spec.veil.copy(alpha = min(1f, spec.flatAlpha + 0.05f)),
                    spec.veil.copy(alpha = spec.flatAlpha),
                ),
            )
            val borderBrush = Brush.linearGradient(
                colors = listOf(
                    Color.White.copy(alpha = 0.95f),
                    Color.White.copy(alpha = 0.26f),
                    Color.White.copy(alpha = 0.58f),
                ),
                start = Offset.Zero,
                end = Offset(w, h),
            )
            val strokePx = 1.dp.toPx()
            val half = strokePx * 0.5f
            val shadowE = 8.dp.toPx()
            val near = SaveDexColors.ShadowTint.copy(alpha = if (tint == GlassTint.Clear) 0.06f else 0.12f)
            val far = SaveDexColors.ShadowTint.copy(alpha = if (tint == GlassTint.Clear) 0.04f else 0.07f)
            val borderStroke = Stroke(width = strokePx)
            val layerSize = IntSize(ceil(w + 2f * margin).toInt(), ceil(h + 2f * margin).toInt())

            onDrawWithContent {
                val s = scene
                val srcLayer = s?.layerFor(source)
                val pos = element.refreshPosition(s)
                // Subscribe to placement changes so a moved element redraws with the right crop.
                element.posX.floatValue
                element.posY.floatValue

                // Soft grounded shadow under the pane.
                drawRoundRect(
                    color = near,
                    topLeft = Offset(shadowE * 0.05f, shadowE * 0.42f),
                    size = Size(w, h),
                    cornerRadius = CornerRadius(radiusPx + shadowE * 0.12f),
                )
                drawRoundRect(
                    color = far,
                    topLeft = Offset(-shadowE * 0.2f, shadowE * 0.12f),
                    size = Size(w + shadowE * 0.4f, h + shadowE * 0.6f),
                    cornerRadius = CornerRadius(radiusPx + shadowE * 0.4f),
                )

                val canDraw = srcLayer != null && w >= 1f && h >= 1f && isHardware()
                if (canDraw && effectOk && !elementLayer.isReleased) {
                    element.source = srcLayer
                    element.offX = margin - pos.x
                    element.offY = margin - pos.y
                    element.down = SCENE_DOWN.toFloat()
                    if (s?.capturing != true && element.needsRecording(layerSize)) {
                        elementLayer.record(layerSize, element.recordBlock)
                    }
                    translate(-margin, -margin) { drawLayer(elementLayer) }
                } else if (canDraw && srcLayer != null) {
                    clipPath(outline) {
                        translate(-pos.x, -pos.y) {
                            scale(SCENE_DOWN.toFloat(), SCENE_DOWN.toFloat(), Offset.Zero) { drawLayer(srcLayer) }
                        }
                    }
                    drawRoundRect(flatBrush, size = pane, cornerRadius = corner)
                } else {
                    drawRoundRect(flatBrush, size = pane, cornerRadius = corner)
                }

                val focus = focusAnim.value
                if (focus > 0.01f) {
                    drawRoundRect(Color.White.copy(alpha = 0.14f * focus), size = pane, cornerRadius = corner)
                }
                val press = pressAnim.value
                if (press > 0.01f) {
                    val blobR = min(max(w, h) * 0.7f, 110.dp.toPx())
                    drawRoundRect(
                        brush = Brush.radialGradient(
                            colors = listOf(Color.White.copy(alpha = 0.42f * press), Color.Transparent),
                            center = Offset(element.pressX.floatValue, element.pressY.floatValue),
                            radius = blobR,
                        ),
                        cornerRadius = CornerRadius(radiusPx),
                        size = Size(w, h),
                    )
                }
                drawRoundRect(
                    brush = borderBrush,
                    topLeft = Offset(half, half),
                    size = Size((w - strokePx).coerceAtLeast(0f), (h - strokePx).coerceAtLeast(0f)),
                    cornerRadius = CornerRadius((radiusPx - half).coerceAtLeast(0f)),
                    style = borderStroke,
                    alpha = 0.78f + 0.22f * focus,
                )
                drawContent()
            }
        }
}

/**
 * Cheap translucent surface for the cells of lists and grids: no capture, no shader. Same veil as Regular glass,
 * so Ink text on it keeps the 4.5:1 target.
 */
fun Modifier.glassCell(
    cornerRadius: Dp = GlassDefaults.CellCorner,
    selected: Boolean = false,
): Modifier {
    val shape = RoundedCornerShape(cornerRadius)
    return this
        .background(
            color = if (selected) SaveDexColors.GlassMintThick.copy(alpha = 0.88f) else SaveDexColors.GlassMint.copy(alpha = 0.72f),
            shape = shape,
        )
        .border(
            width = if (selected) 2.dp else 1.dp,
            color = if (selected) SaveDexColors.Primary else Color.White.copy(alpha = 0.55f),
            shape = shape,
        )
}

/**
 * Frame for a card that is itself a [GlassRoot] with its own scene: clips to the shape, adds a soft shadow and a
 * thin luminous border over the scene.
 */
fun Modifier.glassFrame(cornerRadius: Dp = GlassDefaults.CardCorner): Modifier {
    val shape = RoundedCornerShape(cornerRadius)
    return this
        .drawBehind {
            drawRoundRect(
                color = FrameShadow,
                topLeft = Offset(0f, 8.dp.toPx() * 0.4f),
                size = size,
                cornerRadius = CornerRadius(cornerRadius.toPx()),
            )
        }
        .clip(shape)
        .drawWithCache {
            val stroke = 1.dp.toPx()
            val half = stroke * 0.5f
            val corner = CornerRadius((cornerRadius.toPx() - half).coerceAtLeast(0f))
            val border = Brush.linearGradient(FrameBorder, start = Offset.Zero, end = Offset(size.width, size.height))
            val inner = Size((size.width - stroke).coerceAtLeast(0f), (size.height - stroke).coerceAtLeast(0f))
            val style = Stroke(width = stroke)
            onDrawWithContent {
                drawContent()
                drawRoundRect(border, Offset(half, half), inner, corner, style = style)
            }
        }
}

private val FrameShadow = SaveDexColors.ShadowTint.copy(alpha = 0.14f)
private val FrameBorder = listOf(
    Color.White.copy(alpha = 0.9f),
    Color.White.copy(alpha = 0.22f),
    Color.White.copy(alpha = 0.5f),
)
