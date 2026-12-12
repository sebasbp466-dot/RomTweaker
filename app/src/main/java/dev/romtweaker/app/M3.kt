package dev.romtweaker.app

import android.content.Context
import android.content.res.ColorStateList
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.widget.FrameLayout
import android.graphics.drawable.LayerDrawable
import android.graphics.drawable.Drawable
import android.graphics.drawable.RippleDrawable
import android.os.Build
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.Switch
import android.widget.TextView

/** Layout que reparte chips en varias filas. */
class RtFlow(ctx: Context, private val gap: Int) : ViewGroup(ctx) {
    override fun onMeasure(wSpec: Int, hSpec: Int) {
        val maxW = MeasureSpec.getSize(wSpec) - paddingLeft - paddingRight
        var x = 0
        var y = 0
        var rowH = 0
        for (i in 0 until childCount) {
            val v = getChildAt(i)
            if (v.visibility == View.GONE) continue
            v.measure(MeasureSpec.makeMeasureSpec(maxW, MeasureSpec.AT_MOST), MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED))
            val w = v.measuredWidth
            val h = v.measuredHeight
            if (x > 0 && x + w > maxW) { x = 0; y += rowH + gap; rowH = 0 }
            x += w + gap
            if (h > rowH) rowH = h
        }
        setMeasuredDimension(MeasureSpec.getSize(wSpec), y + rowH + paddingTop + paddingBottom)
    }

    override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) {
        val maxW = r - l - paddingLeft - paddingRight
        var x = 0
        var y = 0
        var rowH = 0
        for (i in 0 until childCount) {
            val v = getChildAt(i)
            if (v.visibility == View.GONE) continue
            val w = v.measuredWidth
            val h = v.measuredHeight
            if (x > 0 && x + w > maxW) { x = 0; y += rowH + gap; rowH = 0 }
            v.layout(paddingLeft + x, paddingTop + y, paddingLeft + x + w, paddingTop + y + h)
            x += w + gap
            if (h > rowH) rowH = h
        }
    }
}

/** Tema «Premium» de RomTweaker: cristal translúcido, acento con degradado, interruptores animados y barra flotante (misma API que el antiguo M3). */
class M3(val ctx: Context, var glass: Boolean) {
    val MP = ViewGroup.LayoutParams.MATCH_PARENT
    val WC = ViewGroup.LayoutParams.WRAP_CONTENT
    val dark: Boolean = (ctx.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
    val density: Float = ctx.resources.displayMetrics.density

    val accent: Int = RtUi.accent(ctx, dark)
    val accent2: Int = RtUi.partner(accent)
    val primary = accent
    val onPrimary = if (dark) 0xFF0A0D18.toInt() else 0xFFFFFFFF.toInt()
    val surface = if (dark) 0xFF07080D.toInt() else 0xFFF1F3F8.toInt()
    val surfaceCont = if (dark) 0xFF14161F.toInt() else 0xFFFFFFFF.toInt()
    val onSurface = if (dark) 0xFFF2F4F9.toInt() else 0xFF0F1219.toInt()
    val onSurfaceVar = if (dark) 0xFF98A0B3.toInt() else 0xFF576076.toInt()
    val outline = if (dark) 0xFF6A7186.toInt() else 0xFF8D94A6.toInt()
    val secContainer = if (dark) 0x24FFFFFF else 0x14000000
    val onSecContainer = onSurface

    val cardA: Float get() = if (glass) 0.50f else 0.90f

    fun dp(v: Int): Int = (v * density + 0.5f).toInt()
    fun a(color: Int, f: Float): Int = (color and 0x00FFFFFF) or ((f * 255).toInt() shl 24)

    fun shape(color: Int, r: Int, strokeW: Int = 0, strokeC: Int = 0): GradientDrawable {
        val g = GradientDrawable()
        g.setColor(color)
        g.cornerRadius = dp(r).toFloat()
        if (strokeW > 0) g.setStroke(dp(strokeW), strokeC)
        return g
    }

    fun ripple(base: GradientDrawable, r: Int): RippleDrawable =
        RippleDrawable(ColorStateList.valueOf(a(onSurface, 0.12f)), base, shape(Color.WHITE, r))

    fun lp(w: Int, h: Int, l: Int = 0, t: Int = 0, r: Int = 0, b: Int = 0): LinearLayout.LayoutParams {
        val p = LinearLayout.LayoutParams(w, h)
        p.setMargins(dp(l), dp(t), dp(r), dp(b))
        return p
    }

    fun tv(s: CharSequence, sp: Float, color: Int, medium: Boolean = false): TextView {
        val t = TextView(ctx)
        t.text = s
        t.textSize = sp
        t.setTextColor(color)
        if (medium) t.typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        if (sp >= 28f) t.letterSpacing = -0.02f else if (sp <= 12.5f) t.letterSpacing = 0.02f
        if (sp in 12.9f..16.5f) t.setLineSpacing(0f, 1.1f)
        return t
    }

    private fun gradient(r: Int): GradientDrawable {
        val g = GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT, intArrayOf(accent, accent2))
        g.cornerRadius = dp(r).toFloat()
        return g
    }

    private fun glassBase(r: Int, strength: Float = 1f): Drawable = GlassCard(dp(r).toFloat(), dark, density, accent, strength)

    fun card(): LinearLayout {
        val l = LinearLayout(ctx)
        l.orientation = LinearLayout.VERTICAL
        l.setPadding(dp(20), dp(18), dp(20), dp(18))
        l.background = if (glass) glassBase(26) else shape(surfaceCont, 26, 1, a(outline, 0.28f))
        return l
    }

    private fun button(text: String, base: Drawable, fg: Int, click: () -> Unit): TextView {
        val t = tv(text, 14.5f, fg, true)
        t.gravity = Gravity.CENTER
        t.minHeight = dp(46)
        t.setPadding(dp(24), dp(10), dp(24), dp(10))
        t.background = RippleDrawable(ColorStateList.valueOf(a(if (fg == onPrimary) Color.WHITE else onSurface, 0.22f)), base, shape(Color.WHITE, 23))
        t.setOnClickListener { click() }
        RtUi.press(t)
        return t
    }

    fun filled(text: String, click: () -> Unit): TextView = button(text, gradient(23), onPrimary, click)
    fun tonal(text: String, click: () -> Unit): TextView = button(text, glassBase(23, 0.9f), onSurface, click)

    fun chip(text: String, selected: Boolean, click: () -> Unit): TextView {
        val t = tv(text, 13f, if (selected) onPrimary else onSurfaceVar, true)
        t.gravity = Gravity.CENTER
        t.minHeight = dp(36)
        t.setPadding(dp(15), dp(7), dp(15), dp(7))
        val base: Drawable = if (selected) gradient(18) else glassBase(18, 0.7f)
        t.background = RippleDrawable(ColorStateList.valueOf(a(onSurface, 0.12f)), base, shape(Color.WHITE, 18))
        t.setOnClickListener { click() }
        RtUi.press(t, 0.95f)
        return t
    }

    /** Elemento de la barra inferior flotante. icon: home, style, bolt, lock o more. */
    fun navItem(icon: String, label: String, sel: Boolean, click: () -> Unit): LinearLayout {
        val l = LinearLayout(ctx)
        l.orientation = LinearLayout.VERTICAL
        l.gravity = Gravity.CENTER_HORIZONTAL
        l.setPadding(0, dp(8), 0, dp(8))
        val kind = when (icon) { "home" -> 0; "style" -> 1; "bolt" -> 2; "lock" -> 3; else -> 4 }
        val pill = FrameLayout(ctx)
        if (sel) {
            val g = GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT, intArrayOf(a(accent, 0.26f), a(accent2, 0.26f)))
            g.cornerRadius = dp(16).toFloat()
            g.setStroke(dp(1), a(accent, 0.38f))
            pill.background = g
        }
        pill.addView(RtIcon(ctx, kind, if (sel) accent else onSurfaceVar), FrameLayout.LayoutParams(dp(24), dp(24), Gravity.CENTER))
        l.addView(pill, lp(dp(58), dp(32)))
        l.addView(tv(label, 11f, if (sel) onSurface else onSurfaceVar, true), lp(WC, WC, 0, 3, 0, 0))
        l.setOnClickListener { click() }
        RtUi.press(l, 0.92f)
        return l
    }

    fun dockBg(): Drawable = LayerDrawable(arrayOf<Drawable>(shape(a(surfaceCont, if (dark) 0.88f else 0.92f), 32), glassBase(32, 1.3f)))

    fun switchRow(title: String, desc: String, on: Boolean, cb: (Boolean) -> Unit): LinearLayout {
        val row = LinearLayout(ctx)
        row.orientation = LinearLayout.HORIZONTAL
        row.gravity = Gravity.CENTER_VERTICAL
        row.setPadding(0, dp(6), 0, dp(6))
        val col = LinearLayout(ctx)
        col.orientation = LinearLayout.VERTICAL
        col.addView(tv(title, 16f, onSurface, true))
        if (desc.isNotEmpty()) col.addView(tv(desc, 13f, onSurfaceVar), lp(MP, WC, 0, 2, 0, 0))
        row.addView(col, LinearLayout.LayoutParams(0, WC, 1f))
        val sw = RtSwitch(ctx, accent, accent2, if (dark) a(Color.WHITE, 0.16f) else a(Color.BLACK, 0.14f))
        sw.jump(on)
        sw.onChange = { v -> cb(v) }
        row.addView(sw, lp(WC, WC, 14, 0, 0, 0))
        row.setOnClickListener { sw.performClick() }
        return row
    }

    fun field(hint: String, value: String): EditText {
        val e = EditText(ctx)
        e.hint = hint
        e.setText(value)
        e.setSingleLine(true)
        e.inputType = InputType.TYPE_CLASS_TEXT
        e.setTextColor(onSurface)
        e.setHintTextColor(onSurfaceVar)
        e.textSize = 15f
        e.setPadding(dp(16), dp(12), dp(16), dp(12))
        e.background = glassBase(14, 0.8f)
        return e
    }
}
