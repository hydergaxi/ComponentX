package com.componentx

import android.graphics.*
import kotlin.math.*

/**
 * Physically-inspired SDF Optical Liquid Glass Engine for ComponentX.
 *
 * Designed for 100% visual parity across Android Home Screen RemoteViews bitmaps (Renderer.kt)
 * and live Jetpack Compose Studio/Gallery previews (WidgetComposable.kt), API 26–34,
 * with zero external native dependencies and full JVM/Robolectric compatibility.
 *
 * Optical pipeline:
 * 1. Base Surface Capture: Renders gradient + optional background photo into an optical buffer
 *    (fixing photo-over-glass occlusion so glass lenses refract real photos too).
 * 2. Fast Separable StackBlur: O(1)/pixel frost blur scaled to widget dimensions.
 * 3. Analytical SDF Bezel + Snell's-Law Refraction + RGB Chromatic Dispersion:
 *    Computes continuous-corner Signed Distance Field (rounded, squircle, pill, circle, arch,
 *    clover, flower, scallop), derives 3D curved bezel surface normals, and displaces R/G/B
 *    channels with separate refractive indices for authentic prismatic lens edges.
 * 4. Full-Resolution Optical Glass Shell:
 *    - Subtle deterministic frosted micro-grain texture
 *    - Directional internal specular caustics driven by glassGlareAngle
 *    - iOS 27 dark-edge inner contrast bevel (keeps clear glass crisp on light & dark wallpapers)
 *    - Prismatic chromatic rim glint + multi-stop directional Fresnel outer specular lip
 */
object LiquidGlassEngine {

    private const val SHAPE_FLAGS = Paint.ANTI_ALIAS_FLAG or Paint.DITHER_FLAG or Paint.FILTER_BITMAP_FLAG
    private const val MAX_OPTICAL_BUFFER_DIM = 320

    @Volatile
    private var cachedNoiseShader: BitmapShader? = null

    /**
     * Shared clip path builder for all 8 ComponentX expressive widget shapes.
     */
    fun buildClipPath(bg: Background, w: Float, h: Float, inset: Float = 0f): Path {
        if (bg.shape == "scallop" || bg.shape == "flower" || bg.shape == "clover") {
            val cx = w / 2f
            val cy = h / 2f
            val rx = max(w / 2f - inset, 1f)
            val ry = max(h / 2f - inset, 1f)
            val petals = when (bg.shape) { "clover" -> 4; "flower" -> 8; else -> 12 }
            val amp = when (bg.shape) { "clover" -> 0.145f; "flower" -> 0.082f; else -> 0.055f }
            val phase = if (bg.shape == "clover") PI else 0.0
            val steps = 180
            val p = Path()
            for (i in 0..steps) {
                val theta = (i.toDouble() / steps) * 2.0 * PI
                val mod = 1f - amp + amp * cos(petals * theta + phase).toFloat()
                val px = cx + rx * mod * cos(theta).toFloat()
                val py = cy + ry * mod * sin(theta).toFloat()
                if (i == 0) p.moveTo(px, py) else p.lineTo(px, py)
            }
            p.close()
            return p
        }
        if (bg.shape == "circle") {
            val rad = max(min(w, h) / 2f - inset, 1f)
            return Path().apply { addCircle(w / 2f, h / 2f, rad, Path.Direction.CW) }
        }
        if (bg.shape == "arch") {
            val topR = max((w - inset * 2f) / 2f, 1f)
            val botR = max(0.20f * min(w, h) - inset, 0f)
            val radii = floatArrayOf(topR, topR, topR, topR, botR, botR, botR, botR)
            return Path().apply { addRoundRect(RectF(inset, inset, w - inset, h - inset), radii, Path.Direction.CW) }
        }
        val effectiveFrac = when (bg.shape) {
            "pill" -> 0.49f
            "squircle" -> bg.radius.coerceIn(0.18f, 0.34f)
            else -> bg.radius.coerceIn(0f, 0.49f)
        }
        val r = max(effectiveFrac * min(w, h) - inset, 0f)
        return Path().apply {
            addRoundRect(RectF(inset, inset, w - inset, h - inset), r, r, Path.Direction.CW)
        }
    }

    /**
     * Renders a standalone clipped optical Liquid Glass background Bitmap (used by WidgetComposable.kt
     * to guarantee 1:1 visual parity with Home Screen RemoteViews).
     */
    fun renderGlassSurfaceBitmap(
        bg: Background,
        w: Int,
        h: Int,
        resolvedColors: IntArray,
        bgAlpha: Float,
        photo: Bitmap?,
        scrimColor: Int?
    ): Bitmap {
        val safeW = max(w, 1)
        val safeH = max(h, 1)
        val out = Bitmap.createBitmap(safeW, safeH, Bitmap.Config.ARGB_8888)
        val c = Canvas(out)
        c.drawFilter = PaintFlagsDrawFilter(0, Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        val clip = buildClipPath(bg, safeW.toFloat(), safeH.toFloat(), inset = 0f)
        c.save()
        c.clipPath(clip)
        drawGlassBackground(c, bg, safeW, safeH, resolvedColors, bgAlpha, photo, scrimColor)
        c.restore()
        return out
    }

    /**
     * Draws the full 5-stage SDF Optical Liquid Glass background onto [c] (caller clips to shape).
     */
    fun drawGlassBackground(
        c: Canvas,
        bg: Background,
        w: Int,
        h: Int,
        resolvedColors: IntArray,
        bgAlpha: Float,
        photo: Bitmap?,
        scrimColor: Int?
    ) {
        val blurAmt = bg.glassBlur.coerceIn(0f, 1f)
        val refractionAmt = bg.glassRefraction.coerceIn(0f, 1f)
        val dispersionAmt = bg.glassDispersion.coerceIn(0f, 1f)
        val darkEdgeAmt = bg.glassDarkEdge.coerceIn(0f, 1f)
        val glareAngle = bg.glassGlareAngle

        val hasBackdrop = bgAlpha > 0.01f || photo != null
        val fullRect = RectF(0f, 0f, w.toFloat(), h.toFloat())

        // Stages 1–3: Offscreen optical buffer (gradient + photo -> StackBlur -> SDF Snell refraction + RGB dispersion)
        if (hasBackdrop) {
            val scale = min(1f, MAX_OPTICAL_BUFFER_DIM.toFloat() / max(w, h).toFloat())
            val bw = max((w * scale).roundToInt(), 4)
            val bh = max((h * scale).roundToInt(), 4)

            val srcBmp = Bitmap.createBitmap(bw, bh, Bitmap.Config.ARGB_8888)
            val sc = Canvas(srcBmp)

            // Stage 1a: Gradient fill
            if (bgAlpha > 0.01f && resolvedColors.isNotEmpty()) {
                val colors = if (resolvedColors.size < 2) intArrayOf(resolvedColors[0], resolvedColors[0]) else resolvedColors
                val rad = Math.toRadians(bg.angle.toDouble())
                val dx = cos(rad).toFloat()
                val dy = sin(rad).toFloat()
                val cx = bw / 2f
                val cy = bh / 2f
                val half = (abs(dx) * bw + abs(dy) * bh) / 2f
                val p = Paint(SHAPE_FLAGS).apply {
                    shader = LinearGradient(
                        cx - dx * half, cy - dy * half,
                        cx + dx * half, cy + dy * half,
                        colors, null, Shader.TileMode.CLAMP
                    )
                }
                sc.drawRect(0f, 0f, bw.toFloat(), bh.toFloat(), p)
            }

            // Stage 1b: Optional background photo (drawn BEFORE optical blur + refraction!)
            if (photo != null) {
                drawCenterCrop(sc, photo, RectF(0f, 0f, bw.toFloat(), bh.toFloat()))
            }

            val pixels = IntArray(bw * bh)
            srcBmp.getPixels(pixels, 0, bw, 0, 0, bw, bh)
            srcBmp.recycle()

            // Stage 2: Separable StackBlur frost pass
            val blurRadius = (min(bw, bh) * 0.065f * blurAmt).roundToInt().coerceIn(0, 28)
            if (blurRadius >= 1) {
                stackBlurInPlace(pixels, bw, bh, blurRadius)
            }

            // Stage 3: Analytical SDF curved-bezel Snell refraction + RGB chromatic dispersion
            val finalPixels = if (refractionAmt > 0.02f || dispersionAmt > 0.02f) {
                applySdfOpticalRefraction(
                    src = pixels,
                    w = bw,
                    h = bh,
                    bg = bg,
                    refraction = refractionAmt,
                    dispersion = dispersionAmt
                )
            } else {
                pixels
            }

            val optBmp = Bitmap.createBitmap(bw, bh, Bitmap.Config.ARGB_8888)
            optBmp.setPixels(finalPixels, 0, bw, 0, 0, bw, bh)
            val bmpPaint = Paint(SHAPE_FLAGS)
            c.drawBitmap(optBmp, null, fullRect, bmpPaint)
            optBmp.recycle()

            // Optional photo overlay scrim (tinted cleanly over refracted photo)
            if (photo != null && scrimColor != null && Color.alpha(scrimColor) > 0) {
                val scrimPaint = Paint(SHAPE_FLAGS).apply { color = scrimColor }
                c.drawRect(fullRect, scrimPaint)
            }
        }

        // Stages 4–5: Full-resolution optical glass shell (caustics, micro-grain, dark-edge bevel, Fresnel rim)
        drawOpticalGlassShell(
            c = c,
            bg = bg,
            w = w.toFloat(),
            h = h.toFloat(),
            blurAmt = blurAmt,
            refractionAmt = refractionAmt,
            dispersionAmt = dispersionAmt,
            darkEdgeAmt = darkEdgeAmt,
            glareAngleDeg = glareAngle,
            hasOpaqueBackdrop = bgAlpha > 0.35f || photo != null
        )
    }

    /**
     * Analytical SDF curved-bezel lens refraction with separate R/G/B Snell displacement.
     */
    private fun applySdfOpticalRefraction(
        src: IntArray,
        w: Int,
        h: Int,
        bg: Background,
        refraction: Float,
        dispersion: Float
    ): IntArray {
        val out = IntArray(w * h)
        val minDim = min(w, h).toFloat()
        val bezel = max(minDim * (0.09f + 0.11f * refraction), 3f)
        val maxShift = minDim * (0.045f + 0.085f * refraction)
        val dispSpread = maxShift * 0.24f * dispersion

        val halfW = w * 0.5f
        val halfH = h * 0.5f
        val effectiveFrac = when (bg.shape) {
            "pill" -> 0.49f
            "squircle" -> bg.radius.coerceIn(0.18f, 0.34f)
            else -> bg.radius.coerceIn(0f, 0.49f)
        }
        val cornerR = effectiveFrac * minDim
        val eps = 1.0f

        for (y in 0 until h) {
            val rowOff = y * w
            val py = y + 0.5f
            for (x in 0 until w) {
                val px = x + 0.5f
                // Distance INSIDE the shape (0 at boundary, positive inward)
                val d = -shapeSdf(px, py, halfW, halfH, cornerR, bg.shape)
                if (d <= 0f || d >= bezel) {
                    out[rowOff + x] = src[rowOff + x]
                    continue
                }

                // Smooth convex lens bezel slope: steep near boundary (t -> 0), flat at bezel interior (t -> 1)
                val t = (d / bezel).coerceIn(0f, 1f)
                val oneMinusT = 1f - t
                // Derivative of spherical/squircle lens profile: strong bending at outer edge, smooth falloff
                val lensWeight = oneMinusT * oneMinusT * (1.25f - 0.25f * oneMinusT)

                // Analytical finite-difference SDF inward normal
                val dx = -shapeSdf(px + eps, py, halfW, halfH, cornerR, bg.shape) -
                    (-shapeSdf(px - eps, py, halfW, halfH, cornerR, bg.shape))
                val dy = -shapeSdf(px, py + eps, halfW, halfH, cornerR, bg.shape) -
                    (-shapeSdf(px, py - eps, halfW, halfH, cornerR, bg.shape))
                val len = hypot(dx, dy).coerceAtLeast(1e-4f)
                val nx = dx / len
                val ny = dy / len

                val baseShift = maxShift * lensWeight
                val gx = px + nx * baseShift
                val gy = py + ny * baseShift

                if (dispersion > 0.02f) {
                    // Snell's-law RGB chromatic dispersion (Red bends less, Blue bends more)
                    val rx = px + nx * (baseShift - dispSpread * lensWeight)
                    val ry = py + ny * (baseShift - dispSpread * lensWeight)
                    val bx = px + nx * (baseShift + dispSpread * lensWeight)
                    val by = py + ny * (baseShift + dispSpread * lensWeight)

                    val cR = sampleBilinear(src, w, h, rx, ry)
                    val cG = sampleBilinear(src, w, h, gx, gy)
                    val cB = sampleBilinear(src, w, h, bx, by)

                    val a = ((Color.alpha(cR) + Color.alpha(cG) * 2 + Color.alpha(cB)) ushr 2).coerceIn(0, 255)
                    val r = Color.red(cR)
                    val g = Color.green(cG)
                    val b = Color.blue(cB)
                    out[rowOff + x] = Color.argb(a, r, g, b)
                } else {
                    out[rowOff + x] = sampleBilinear(src, w, h, gx, gy)
                }
            }
        }
        return out
    }

    /**
     * Analytical Signed Distance Field (negative inside, 0 on boundary, positive outside)
     * matching all 8 ComponentX widget shapes.
     */
    private fun shapeSdf(
        px: Float,
        py: Float,
        halfW: Float,
        halfH: Float,
        cornerR: Float,
        shape: String
    ): Float {
        val x = px - halfW
        val y = py - halfH
        return when (shape) {
            "circle" -> {
                val r = min(halfW, halfH)
                hypot(x, y) - r
            }
            "scallop", "flower", "clover" -> {
                val petals = when (shape) { "clover" -> 4; "flower" -> 8; else -> 12 }
                val amp = when (shape) { "clover" -> 0.145f; "flower" -> 0.082f; else -> 0.055f }
                val phase = if (shape == "clover") PI else 0.0
                val theta = atan2(y.toDouble(), x.toDouble())
                val mod = 1f - amp + amp * cos(petals * theta + phase).toFloat()
                val rx = max(halfW * mod, 1f)
                val ry = max(halfH * mod, 1f)
                val nx = x / rx
                val ny = y / ry
                (hypot(nx, ny) - 1f) * min(rx, ry)
            }
            "arch" -> {
                val r = if (y < 0f) halfW else (0.20f * min(halfW, halfH) * 2f)
                roundedBoxSdf(x, y, halfW, halfH, min(r, min(halfW, halfH)))
            }
            "squircle" -> {
                // Continuous superellipse-blended rounded box for Apple-style G2 corners
                val r = cornerR.coerceAtMost(min(halfW, halfH))
                val qx = abs(x) - (halfW - r)
                val qy = abs(y) - (halfH - r)
                val ox = max(qx, 0f)
                val oy = max(qy, 0f)
                // Lp norm p=2.4 gives softer continuous curvature than circular p=2.0
                val pDist = if (ox > 0f || oy > 0f) {
                    (ox.toDouble().pow(2.4) + oy.toDouble().pow(2.4)).pow(1.0 / 2.4).toFloat()
                } else 0f
                pDist + min(max(qx, qy), 0f) - r
            }
            else -> {
                roundedBoxSdf(x, y, halfW, halfH, cornerR.coerceAtMost(min(halfW, halfH)))
            }
        }
    }

    private fun roundedBoxSdf(x: Float, y: Float, bx: Float, by: Float, r: Float): Float {
        val qx = abs(x) - (bx - r)
        val qy = abs(y) - (by - r)
        return hypot(max(qx, 0f), max(qy, 0f)) + min(max(qx, qy), 0f) - r
    }

    private fun sampleBilinear(src: IntArray, w: Int, h: Int, fx: Float, fy: Float): Int {
        val cx = fx.coerceIn(0f, (w - 1).toFloat())
        val cy = fy.coerceIn(0f, (h - 1).toFloat())
        val x0 = cx.toInt()
        val y0 = cy.toInt()
        val x1 = min(x0 + 1, w - 1)
        val y1 = min(y0 + 1, h - 1)
        val tx = cx - x0
        val ty = cy - y0

        val c00 = src[y0 * w + x0]
        val c10 = src[y0 * w + x1]
        val c01 = src[y1 * w + x0]
        val c11 = src[y1 * w + x1]

        val w00 = (1f - tx) * (1f - ty)
        val w10 = tx * (1f - ty)
        val w01 = (1f - tx) * ty
        val w11 = tx * ty

        val a = (Color.alpha(c00) * w00 + Color.alpha(c10) * w10 + Color.alpha(c01) * w01 + Color.alpha(c11) * w11).roundToInt().coerceIn(0, 255)
        val r = (Color.red(c00) * w00 + Color.red(c10) * w10 + Color.red(c01) * w01 + Color.red(c11) * w11).roundToInt().coerceIn(0, 255)
        val g = (Color.green(c00) * w00 + Color.green(c10) * w10 + Color.green(c01) * w01 + Color.green(c11) * w11).roundToInt().coerceIn(0, 255)
        val b = (Color.blue(c00) * w00 + Color.blue(c10) * w10 + Color.blue(c01) * w01 + Color.blue(c11) * w11).roundToInt().coerceIn(0, 255)
        return Color.argb(a, r, g, b)
    }

    /**
     * Full-resolution vector optical glass shell:
     * internal caustics, frosted micro-grain, iOS 27 dark-edge contrast bevel,
     * prismatic chromatic rim glint, and directional Fresnel outer specular lip.
     */
    private fun drawOpticalGlassShell(
        c: Canvas,
        bg: Background,
        w: Float,
        h: Float,
        blurAmt: Float,
        refractionAmt: Float,
        dispersionAmt: Float,
        darkEdgeAmt: Float,
        glareAngleDeg: Int,
        hasOpaqueBackdrop: Boolean
    ) {
        val minDim = min(w, h)
        val rad = Math.toRadians(glareAngleDeg.toDouble())
        val lx = cos(rad).toFloat()
        val ly = sin(rad).toFloat()
        val cx = w * 0.5f
        val cy = h * 0.5f
        val halfSpan = (abs(lx) * w + abs(ly) * h) * 0.5f

        // 1. Subtle glass body luminance lift (gives translucent crystal volume even on transparent widgets)
        val bodyLiftAlpha = if (hasOpaqueBackdrop) 22 else 34
        val bodyPaint = Paint(SHAPE_FLAGS).apply {
            shader = LinearGradient(
                cx - lx * halfSpan, cy - ly * halfSpan,
                cx + lx * halfSpan, cy + ly * halfSpan,
                intArrayOf(
                    Color.argb((bodyLiftAlpha * 1.4f).roundToInt().coerceIn(0, 255), 255, 255, 255),
                    Color.argb((bodyLiftAlpha * 0.35f).roundToInt().coerceIn(0, 255), 255, 255, 255),
                    Color.argb(0, 255, 255, 255),
                    Color.argb((bodyLiftAlpha * 0.55f).roundToInt().coerceIn(0, 255), 255, 255, 255)
                ),
                floatArrayOf(0f, 0.32f, 0.68f, 1f),
                Shader.TileMode.CLAMP
            )
        }
        c.drawRect(0f, 0f, w, h, bodyPaint)

        // 2. Curved directional internal specular caustic bloom (primary light corner + soft opposing bounce)
        val primaryX = cx - lx * (w * 0.42f)
        val primaryY = cy - ly * (h * 0.42f)
        val primaryRadius = max(w, h) * 0.72f
        val causticAlpha = ((34 + 34 * refractionAmt)).roundToInt().coerceIn(0, 95)
        val primaryCaustic = Paint(SHAPE_FLAGS).apply {
            shader = RadialGradient(
                primaryX, primaryY, max(primaryRadius, 1f),
                intArrayOf(
                    Color.argb(causticAlpha, 255, 255, 255),
                    Color.argb((causticAlpha * 0.32f).roundToInt(), 255, 255, 255),
                    Color.TRANSPARENT
                ),
                floatArrayOf(0f, 0.42f, 1f),
                Shader.TileMode.CLAMP
            )
        }
        c.drawRect(0f, 0f, w, h, primaryCaustic)

        val bounceX = cx + lx * (w * 0.46f)
        val bounceY = cy + ly * (h * 0.46f)
        val bounceAlpha = ((18 + 22 * refractionAmt)).roundToInt().coerceIn(0, 60)
        val bounceCaustic = Paint(SHAPE_FLAGS).apply {
            shader = RadialGradient(
                bounceX, bounceY, max(minDim * 0.68f, 1f),
                intArrayOf(
                    Color.argb(bounceAlpha, 228, 244, 255),
                    Color.TRANSPARENT
                ),
                null,
                Shader.TileMode.CLAMP
            )
        }
        c.drawRect(0f, 0f, w, h, bounceCaustic)

        // 3. Subtle frosted micro-grain texture (prevents flat digital gradient banding)
        if (blurAmt > 0.08f) {
            val grainPaint = Paint(SHAPE_FLAGS).apply {
                shader = getOrCreateMicroGrainShader()
                alpha = (6 + 10 * blurAmt).roundToInt().coerceIn(4, 18)
            }
            c.drawRect(0f, 0f, w, h, grainPaint)
        }

        // 4. iOS 27 Dark-Edge inner contrast bevel (sits just inside the bright outer lip)
        if (darkEdgeAmt > 0.02f) {
            val darkWidth = (minDim * 0.014f).coerceIn(1.8f, 7.5f)
            val darkInset = darkWidth * 1.15f
            val darkPath = buildClipPath(bg, w, h, inset = darkInset)
            val darkAlphaStrong = (darkEdgeAmt * 115f).roundToInt().coerceIn(0, 145)
            val darkAlphaSoft = (darkEdgeAmt * 42f).roundToInt().coerceIn(0, 65)
            val darkPaint = Paint(SHAPE_FLAGS).apply {
                style = Paint.Style.STROKE
                strokeWidth = darkWidth
                shader = LinearGradient(
                    cx - lx * halfSpan, cy - ly * halfSpan,
                    cx + lx * halfSpan, cy + ly * halfSpan,
                    intArrayOf(
                        Color.argb(darkAlphaSoft, 8, 12, 22),
                        Color.argb((darkAlphaSoft * 0.5f).roundToInt(), 8, 12, 22),
                        Color.argb(darkAlphaStrong, 6, 10, 18)
                    ),
                    floatArrayOf(0f, 0.45f, 1f),
                    Shader.TileMode.CLAMP
                )
            }
            c.drawPath(darkPath, darkPaint)
        }

        // 5. Prismatic chromatic rim glint (cyan/violet optical dispersion halo along the inner bezel)
        if (dispersionAmt > 0.04f) {
            val prismWidth = (minDim * 0.011f).coerceIn(1.4f, 5.5f)
            val prismInset = prismWidth * 0.85f
            val prismPath = buildClipPath(bg, w, h, inset = prismInset)
            val prismAlpha = (dispersionAmt * 88f).roundToInt().coerceIn(0, 105)
            val prismPaint = Paint(SHAPE_FLAGS).apply {
                style = Paint.Style.STROKE
                strokeWidth = prismWidth
                shader = LinearGradient(
                    cx - lx * halfSpan, cy - ly * halfSpan,
                    cx + lx * halfSpan, cy + ly * halfSpan,
                    intArrayOf(
                        Color.argb(prismAlpha, 125, 232, 255),          // Cyan refraction highlight
                        Color.argb((prismAlpha * 0.15f).roundToInt(), 255, 255, 255),
                        Color.argb(0, 255, 255, 255),
                        Color.argb((prismAlpha * 0.78f).roundToInt(), 196, 146, 255)  // Violet opposing dispersion
                    ),
                    floatArrayOf(0f, 0.30f, 0.65f, 1f),
                    Shader.TileMode.CLAMP
                )
            }
            c.drawPath(prismPath, prismPaint)
        }

        // 6. Directional Fresnel outer specular rim (sculpted thick-glass outer lip)
        val rimWidth = (minDim * 0.010f).coerceIn(1.5f, 4.5f)
        val rimPath = buildClipPath(bg, w, h, inset = rimWidth * 0.5f)
        val primaryRimAlpha = (165 + 75 * refractionAmt).roundToInt().coerceIn(140, 240)
        val secondaryRimAlpha = (78 + 52 * refractionAmt).roundToInt().coerceIn(60, 140)
        val rimPaint = Paint(SHAPE_FLAGS).apply {
            style = Paint.Style.STROKE
            strokeWidth = rimWidth
            shader = LinearGradient(
                cx - lx * halfSpan, cy - ly * halfSpan,
                cx + lx * halfSpan, cy + ly * halfSpan,
                intArrayOf(
                    Color.argb(primaryRimAlpha, 255, 255, 255),
                    Color.argb(42, 255, 255, 255),
                    Color.argb(18, 255, 255, 255),
                    Color.argb(secondaryRimAlpha, 255, 255, 255)
                ),
                floatArrayOf(0f, 0.34f, 0.68f, 1f),
                Shader.TileMode.CLAMP
            )
        }
        c.drawPath(rimPath, rimPaint)
    }

    private fun getOrCreateMicroGrainShader(): BitmapShader {
        cachedNoiseShader?.let { return it }
        val size = 64
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val px = IntArray(size * size)
        var seed = 0x5A17C3E9
        for (i in px.indices) {
            // Fast xorshift32 deterministic grain
            seed = seed xor (seed shl 13)
            seed = seed xor (seed ushr 17)
            seed = seed xor (seed shl 5)
            val v = (seed and 0xFF)
            px[i] = Color.argb(255, v, v, v)
        }
        bmp.setPixels(px, 0, size, 0, 0, size, size)
        val shader = BitmapShader(bmp, Shader.TileMode.REPEAT, Shader.TileMode.REPEAT)
        cachedNoiseShader = shader
        return shader
    }

    private fun drawCenterCrop(c: Canvas, src: Bitmap, dst: RectF) {
        val srcRatio = src.width.toFloat() / max(src.height, 1)
        val dstRatio = dst.width() / max(dst.height(), 1f)
        val srcRect = if (srcRatio > dstRatio) {
            val newW = (src.height * dstRatio).toInt()
            val xOff = (src.width - newW) / 2
            Rect(xOff, 0, xOff + newW, src.height)
        } else {
            val newH = (src.width / dstRatio).toInt()
            val yOff = (src.height - newH) / 2
            Rect(0, yOff, src.width, yOff + newH)
        }
        c.drawBitmap(src, srcRect, dst, Paint(SHAPE_FLAGS))
    }

    /**
     * Fast separable 2-pass StackBlur (O(1) per pixel regardless of radius).
     * Works identically on API 26–34 and Robolectric JVM tests without RenderScript.
     */
    private fun stackBlurInPlace(pix: IntArray, w: Int, h: Int, radius: Int) {
        if (radius < 1 || w < 2 || h < 2) return
        val wm = w - 1
        val hm = h - 1
        val wh = w * h
        val div = radius + radius + 1

        val a = IntArray(wh)
        val r = IntArray(wh)
        val g = IntArray(wh)
        val b = IntArray(wh)
        val vmin = IntArray(max(w, h))

        var divsum = (div + 1) shr 1
        divsum *= divsum
        val dv = IntArray(256 * divsum)
        for (i in dv.indices) dv[i] = i / divsum

        val stack = Array(div) { IntArray(4) }
        val r1 = radius + 1

        var yw = 0
        var yi = 0
        for (y in 0 until h) {
            var asum = 0; var rsum = 0; var gsum = 0; var bsum = 0
            var aoutsum = 0; var routsum = 0; var goutsum = 0; var boutsum = 0
            var ainsum = 0; var rinsum = 0; var ginsum = 0; var binsum = 0

            for (i in -radius..radius) {
                val p = pix[yi + min(wm, max(i, 0))]
                val sir = stack[i + radius]
                sir[0] = (p ushr 24) and 0xFF
                sir[1] = (p ushr 16) and 0xFF
                sir[2] = (p ushr 8) and 0xFF
                sir[3] = p and 0xFF
                val rbs = r1 - abs(i)
                asum += sir[0] * rbs; rsum += sir[1] * rbs; gsum += sir[2] * rbs; bsum += sir[3] * rbs
                if (i > 0) {
                    ainsum += sir[0]; rinsum += sir[1]; ginsum += sir[2]; binsum += sir[3]
                } else {
                    aoutsum += sir[0]; routsum += sir[1]; goutsum += sir[2]; boutsum += sir[3]
                }
            }
            var stackpointer = radius
            for (x in 0 until w) {
                a[yi] = dv[asum]; r[yi] = dv[rsum]; g[yi] = dv[gsum]; b[yi] = dv[bsum]
                asum -= aoutsum; rsum -= routsum; gsum -= goutsum; bsum -= boutsum

                val stackstart = (stackpointer - radius + div) % div
                val sir = stack[stackstart]
                aoutsum -= sir[0]; routsum -= sir[1]; goutsum -= sir[2]; boutsum -= sir[3]

                if (y == 0) vmin[x] = min(x + radius + 1, wm)
                val p = pix[yw + vmin[x]]
                sir[0] = (p ushr 24) and 0xFF
                sir[1] = (p ushr 16) and 0xFF
                sir[2] = (p ushr 8) and 0xFF
                sir[3] = p and 0xFF

                ainsum += sir[0]; rinsum += sir[1]; ginsum += sir[2]; binsum += sir[3]
                asum += ainsum; rsum += rinsum; gsum += ginsum; bsum += binsum

                stackpointer = (stackpointer + 1) % div
                val sirNext = stack[stackpointer]
                aoutsum += sirNext[0]; routsum += sirNext[1]; goutsum += sirNext[2]; boutsum += sirNext[3]
                ainsum -= sirNext[0]; rinsum -= sirNext[1]; ginsum -= sirNext[2]; binsum -= sirNext[3]
                yi++
            }
            yw += w
        }

        for (x in 0 until w) {
            var asum = 0; var rsum = 0; var gsum = 0; var bsum = 0
            var aoutsum = 0; var routsum = 0; var goutsum = 0; var boutsum = 0
            var ainsum = 0; var rinsum = 0; var ginsum = 0; var binsum = 0
            var yp = -radius * w
            for (i in -radius..radius) {
                yi = max(0, yp) + x
                val sir = stack[i + radius]
                sir[0] = a[yi]; sir[1] = r[yi]; sir[2] = g[yi]; sir[3] = b[yi]
                val rbs = r1 - abs(i)
                asum += a[yi] * rbs; rsum += r[yi] * rbs; gsum += g[yi] * rbs; bsum += b[yi] * rbs
                if (i > 0) {
                    ainsum += sir[0]; rinsum += sir[1]; ginsum += sir[2]; binsum += sir[3]
                } else {
                    aoutsum += sir[0]; routsum += sir[1]; goutsum += sir[2]; boutsum += sir[3]
                }
                if (i < hm) yp += w
            }
            yi = x
            var stackpointer = radius
            for (y in 0 until h) {
                pix[yi] = (dv[asum] shl 24) or (dv[rsum] shl 16) or (dv[gsum] shl 8) or dv[bsum]
                asum -= aoutsum; rsum -= routsum; gsum -= goutsum; bsum -= boutsum

                val stackstart = (stackpointer - radius + div) % div
                val sir = stack[stackstart]
                aoutsum -= sir[0]; routsum -= sir[1]; goutsum -= sir[2]; boutsum -= sir[3]

                if (x == 0) vmin[y] = min(y + r1, hm) * w
                val p = x + vmin[y]
                sir[0] = a[p]; sir[1] = r[p]; sir[2] = g[p]; sir[3] = b[p]

                ainsum += sir[0]; rinsum += sir[1]; ginsum += sir[2]; binsum += sir[3]
                asum += ainsum; rsum += rinsum; gsum += ginsum; bsum += binsum

                stackpointer = (stackpointer + 1) % div
                val sirNext = stack[stackpointer]
                aoutsum += sirNext[0]; routsum += sirNext[1]; goutsum += sirNext[2]; boutsum += sirNext[3]
                ainsum -= sirNext[0]; rinsum -= sirNext[1]; ginsum -= sirNext[2]; binsum -= sirNext[3]
                yi += w
            }
        }
    }
}
