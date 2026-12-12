package dev.romtweaker.app

import android.animation.ObjectAnimator
import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorFilter
import android.graphics.LinearGradient
import android.graphics.Outline
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.RadialGradient
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.animation.AccelerateDecelerateInterpolator
import android.view.animation.DecelerateInterpolator
import android.view.animation.OvershootInterpolator
import android.widget.FrameLayout
import android.widget.TextView

/** Tema «Premium»: acento vivo, animaciones de pulsación y entrada, desenfoque barato y gradientes de texto. */
object RtUi {
    /** Acento del sistema (Material You) avivado para que se vea nítido sobre cristal. */
    fun accent(ctx: Context, dark: Boolean): Int {
        var c = if (dark) 0xFF8AA9FF.toInt() else 0xFF3F5BFF.toInt()
        if (Build.VERSION.SDK_INT >= 31) {
            try { c = ctx.getColor(if (dark) android.R.color.system_accent1_300 else android.R.color.system_accent1_600) } catch (e: Throwable) { RtLog.swallow(e) }
        }
        val h = FloatArray(3)
        Color.colorToHSV(c, h)
        if (dark) { h[1] = h[1].coerceIn(0.42f, 0.85f); h[2] = h[2].coerceIn(0.92f, 1f) } else { h[1] = h[1].coerceIn(0.55f, 1f); h[2] = h[2].coerceIn(0.55f, 0.85f) }
        return Color.HSVToColor(h)
    }

    /** Segundo color del degradado: el mismo acento girado en el círculo cromático. */
    fun partner(c: Int): Int {
        val h = FloatArray(3)
        Color.colorToHSV(c, h)
        h[0] = (h[0] + 42f) % 360f
        return Color.HSVToColor(h)
    }

    fun press(v: View, depth: Float = 0.965f) {
        v.setOnTouchListener { x, e ->
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> x.animate().scaleX(depth).scaleY(depth).setDuration(110).setInterpolator(DecelerateInterpolator()).start()
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> x.animate().scaleX(1f).scaleY(1f).setDuration(280).setInterpolator(OvershootInterpolator(2.2f)).start()
            }
            false
        }
    }

    /** Los bloques de una página entran uno tras otro (fundido + subida suave). */
    fun enter(g: ViewGroup) {
        val d = g.resources.displayMetrics.density
        val n = minOf(g.childCount, 14)
        for (i in 0 until n) {
            val c = g.getChildAt(i)
            c.alpha = 0f
            c.translationY = 16f * d
            c.animate().alpha(1f).translationY(0f).setStartDelay(i * 30L).setDuration(380).setInterpolator(DecelerateInterpolator(1.7f)).start()
        }
    }

    /** Desenfoque barato: reduce y vuelve a ampliar con filtrado (vale para un fondo ambiental). */
    fun softBlur(src: Bitmap): Bitmap {
        return try {
            val w = maxOf(8, src.width / 14)
            val h = maxOf(8, src.height / 14)
            val a = Bitmap.createScaledBitmap(src, w, h, true)
            val b = Bitmap.createScaledBitmap(a, maxOf(4, w / 2), maxOf(4, h / 2), true)
            Bitmap.createScaledBitmap(b, w, h, true)
        } catch (e: Throwable) { RtLog.swallow(e); src }
    }

    fun gradText(t: TextView, c1: Int, c2: Int) {
        t.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ ->
            val w = t.paint.measureText(t.text.toString())
            if (w > 0f) { t.paint.shader = LinearGradient(0f, 0f, w, 0f, c1, c2, Shader.TileMode.CLAMP); t.invalidate() }
        }
    }
}

/** Tarjeta de cristal: relleno translúcido, luz superior, tinte de acento y borde degradado. */
class GlassCard(private val radius: Float, private val dark: Boolean, private val density: Float, private val accent: Int, private val strength: Float = 1f) : Drawable() {
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val tint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val shine = Paint(Paint.ANTI_ALIAS_FLAG)
    private val rim = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val r = RectF()
    private val g = RectF()

    private fun al(a: Float, c: Int) = (c and 0x00FFFFFF) or ((a.coerceIn(0f, 1f) * 255).toInt() shl 24)

    override fun onBoundsChange(b: Rect) {
        val w = b.width().toFloat()
        val h = b.height().toFloat()
        val white = 0xFFFFFFFF.toInt()
        if (dark) fill.shader = LinearGradient(0f, 0f, 0f, h, al(0.10f * strength, white), al(0.045f * strength, white), Shader.TileMode.CLAMP)
        else fill.shader = LinearGradient(0f, 0f, 0f, h, al(0.82f, white), al(0.66f, white), Shader.TileMode.CLAMP)
        tint.shader = RadialGradient(w * 0.95f, h * 1.05f, maxOf(w, h) * 0.85f, al(if (dark) 0.12f else 0.09f, accent), 0, Shader.TileMode.CLAMP)
        rim.strokeWidth = density
        rim.shader = LinearGradient(0f, 0f, w, h, intArrayOf(al(if (dark) 0.36f else 0.95f, white), al(if (dark) 0.05f else 0.35f, white), al(if (dark) 0.16f else 0.65f, white)), floatArrayOf(0f, 0.55f, 1f), Shader.TileMode.CLAMP)
        shine.shader = LinearGradient(0f, 0f, 0f, h * 0.38f, al(if (dark) 0.10f else 0.55f, white), 0, Shader.TileMode.CLAMP)
    }

    override fun draw(c: Canvas) {
        r.set(bounds)
        c.drawRoundRect(r, radius, radius, fill)
        c.drawRoundRect(r, radius, radius, tint)
        g.set(r.left + density, r.top + density, r.right - density, r.top + r.height() * 0.38f)
        c.drawRoundRect(g, radius, radius, shine)
        val h = rim.strokeWidth / 2f
        r.inset(h, h)
        c.drawRoundRect(r, radius, radius, rim)
    }

    override fun getOutline(o: Outline) { o.setRoundRect(bounds, radius) }
    override fun setAlpha(a: Int) {}
    override fun setColorFilter(f: ColorFilter?) {}
    @Suppress("OVERRIDE_DEPRECATION") override fun getOpacity() = PixelFormat.TRANSLUCENT
}

/** Interruptor animado: pista con degradado de acento y pulgar con rebote. */
class RtSwitch(ctx: Context, private val on1: Int, private val on2: Int, private val offC: Int) : View(ctx) {
    var checked = false
        private set
    var onChange: ((Boolean) -> Unit)? = null
    private var t = 0f
    private var anim: ValueAnimator? = null
    private val tp = Paint(Paint.ANTI_ALIAS_FLAG)
    private val th = Paint(Paint.ANTI_ALIAS_FLAG)
    private val rr = RectF()
    private val d = ctx.resources.displayMetrics.density

    init {
        isClickable = true
        th.color = 0xFFFFFFFF.toInt()
        th.setShadowLayer(3f * d, 0f, 1.2f * d, 0x66000000)
        setOnClickListener { set(!checked, true) }
    }

    fun jump(v: Boolean) { anim?.cancel(); checked = v; t = if (v) 1f else 0f; invalidate() }

    fun set(v: Boolean, user: Boolean) {
        if (v == checked) return
        checked = v
        anim?.cancel()
        val a = ValueAnimator.ofFloat(t, if (v) 1f else 0f)
        a.duration = 280
        a.interpolator = OvershootInterpolator(1.5f)
        a.addUpdateListener { t = it.animatedValue as Float; invalidate() }
        a.start()
        anim = a
        if (user) {
            try { performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK) } catch (e: Throwable) { RtLog.swallow(e) }
            onChange?.invoke(v)
        }
    }

    override fun onMeasure(w: Int, h: Int) { setMeasuredDimension((52 * d).toInt(), (32 * d).toInt()) }

    override fun onDraw(c: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        val k = t.coerceIn(0f, 1f)
        rr.set(0f, 0f, w, h)
        tp.shader = null
        tp.color = offC
        c.drawRoundRect(rr, h / 2f, h / 2f, tp)
        if (k > 0f) {
            tp.shader = LinearGradient(0f, 0f, w, 0f, on1, on2, Shader.TileMode.CLAMP)
            tp.alpha = (k * 255).toInt()
            c.drawRoundRect(rr, h / 2f, h / 2f, tp)
        }
        val pad = 3.5f * d
        val rad = h / 2f - pad
        val cx = pad + rad + t * (w - 2f * pad - 2f * rad)
        c.drawCircle(cx, h / 2f, rad, th)
    }
}

/** Iconos de la barra inferior dibujados con trazos (sin recursos). 0 inicio, 1 estilos, 2 módulo, 3 bloqueo, 4 más. */
class RtIcon(ctx: Context, private val kind: Int, var tint: Int) : View(ctx) {
    private val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND; strokeWidth = 1.9f }
    private val path = Path()
    private val oval = RectF()

    override fun onDraw(c: Canvas) {
        val s = minOf(width, height) / 24f
        c.save()
        c.translate((width - 24f * s) / 2f, (height - 24f * s) / 2f)
        c.scale(s, s)
        p.color = tint
        path.reset()
        when (kind) {
            0 -> {
                path.moveTo(3.5f, 11f); path.lineTo(12f, 3.5f); path.lineTo(20.5f, 11f)
                path.moveTo(5.5f, 9.5f); path.lineTo(5.5f, 19.5f); path.lineTo(18.5f, 19.5f); path.lineTo(18.5f, 9.5f)
                path.moveTo(10f, 19.5f); path.lineTo(10f, 14f); path.lineTo(14f, 14f); path.lineTo(14f, 19.5f)
            }
            1 -> {
                path.moveTo(11f, 4f); path.quadTo(11.6f, 10.6f, 18f, 12f); path.quadTo(11.6f, 13.4f, 11f, 20f); path.quadTo(10.4f, 13.4f, 4f, 12f); path.quadTo(10.4f, 10.6f, 11f, 4f)
                path.moveTo(19f, 3.5f); path.lineTo(19f, 7.5f); path.moveTo(17f, 5.5f); path.lineTo(21f, 5.5f)
            }
            2 -> {
                path.moveTo(13.5f, 2.5f); path.lineTo(5.5f, 13.2f); path.lineTo(11.2f, 13.2f); path.lineTo(10.5f, 21.5f)
                path.lineTo(18.5f, 10.8f); path.lineTo(12.8f, 10.8f); path.close()
            }
            3 -> {
                c.drawRoundRect(5.5f, 10.5f, 18.5f, 21f, 3f, 3f, p)
                oval.set(8.5f, 4f, 15.5f, 11f)
                path.moveTo(8.5f, 10.5f); path.lineTo(8.5f, 7.5f); path.arcTo(oval, 180f, 180f); path.lineTo(15.5f, 10.5f)
            }
            else -> {
                c.drawRoundRect(4f, 4f, 10.5f, 10.5f, 2.2f, 2.2f, p); c.drawRoundRect(13.5f, 4f, 20f, 10.5f, 2.2f, 2.2f, p)
                c.drawRoundRect(4f, 13.5f, 10.5f, 20f, 2.2f, 2.2f, p); c.drawRoundRect(13.5f, 13.5f, 20f, 20f, 2.2f, 2.2f, p)
            }
        }
        c.drawPath(path, p)
        c.restore()
    }
}

/** Fondo ambiental: tres resplandores de color que flotan despacio detrás del contenido. */
class AuroraView(ctx: Context, private val dark: Boolean, c1: Int, c2: Int) : FrameLayout(ctx) {
    private val anims = ArrayList<ObjectAnimator>()

    init {
        blob(c1, 360, Gravity.TOP or Gravity.START, -120f, -80f, 90f, 120f, 17000L, if (dark) 0.30f else 0.26f)
        blob(c2, 320, Gravity.CENTER_VERTICAL or Gravity.END, 130f, 60f, -80f, -110f, 21000L, if (dark) 0.26f else 0.22f)
        blob(0xFF2BD4C5.toInt(), 300, Gravity.BOTTOM or Gravity.START, -90f, 90f, 110f, -60f, 25000L, if (dark) 0.18f else 0.16f)
    }

    private fun blob(color: Int, sizeDp: Int, grav: Int, x: Float, y: Float, dx: Float, dy: Float, dur: Long, alpha: Float) {
        val d = resources.displayMetrics.density
        val g = GradientDrawable()
        g.shape = GradientDrawable.OVAL
        g.gradientType = GradientDrawable.RADIAL_GRADIENT
        g.gradientRadius = sizeDp * d / 2f
        g.colors = intArrayOf((color and 0x00FFFFFF) or ((alpha * 255).toInt() shl 24), color and 0x00FFFFFF)
        val v = View(context)
        v.background = g
        addView(v, LayoutParams((sizeDp * d).toInt(), (sizeDp * d).toInt(), grav))
        v.translationX = x * d
        v.translationY = y * d
        for ((prop, a, b) in listOf(Triple("translationX", x * d, (x + dx) * d), Triple("translationY", y * d, (y + dy) * d))) {
            val an = ObjectAnimator.ofFloat(v, prop, a, b)
            an.duration = dur
            an.repeatCount = ValueAnimator.INFINITE
            an.repeatMode = ValueAnimator.REVERSE
            an.interpolator = AccelerateDecelerateInterpolator()
            an.start()
            anims.add(an)
        }
    }

    fun pause() { for (a in anims) try { a.pause() } catch (e: Throwable) { RtLog.swallow(e) } }
    fun resume() { for (a in anims) try { a.resume() } catch (e: Throwable) { RtLog.swallow(e) } }
}
