package dev.romtweaker.app

import android.app.WallpaperManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RenderEffect
import android.graphics.RuntimeShader
import android.graphics.Shader
import android.graphics.Typeface
import android.os.Build
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.view.ViewGroup
import android.widget.TextView
import java.io.File
import java.util.Calendar

/** Configuración del reloj del editor estilo HyperOS (se guarda como texto clave=valor). */
object StudioTime {
    fun now(sample: Boolean): java.util.Calendar {
        val c = java.util.Calendar.getInstance()
        if (sample) { c.set(2025, java.util.Calendar.APRIL, 6, 5, 36, 0) }
        return c
    }
}

class StudioCfg {
    var layout = "stack"
    var wght = 500
    var wdth = 90
    var rond = 0
    var slnt = 0
    var fx = "glass"
    var tr = 40
    var color = 0xFFFFFFFF.toInt()
    var size = 170
    var top = 110f
    var cx = 0f
    var sc = 100f
    var date = true
    var font = "flex"
    var ol = 0
    var ic = 0          // 0 = reloj propio, 1..60 = reloj de Iconify
    var c2 = 0          // segundo color (degradado); 0 = ninguno
    var glow = 0        // brillo suave 0..100
    var shadow = 0      // sombra 0..100
    var cmode = 0       // 0 manual, 1 adaptar al fondo, 2 Material You, 3 Material You dúo, 5 colores originales (Iconify)
    var xs = 100        // estiramiento horizontal %
    var ys = 100        // estiramiento vertical %
    var gap = 10        // separación entre líneas %
    var sig = ""        // firma
    var datef = 0       // formato de fecha
    var an = 1          // estilo del reloj de agujas (layout analog)
    var depth = 0       // 1 = sujeto del fondo por delante del reloj
    var cs = ""         // diseño personalizado (JSON) para layout "custom"

    fun enc(): String = "layout=$layout;wght=$wght;wdth=$wdth;rond=$rond;slnt=$slnt;fx=$fx;tr=$tr;color=$color;size=$size;top=$top;cx=$cx;sc=$sc;date=${if (date) 1 else 0};font=$font;ol=$ol;ic=$ic;c2=$c2;glow=$glow;shadow=$shadow;cmode=$cmode;xs=$xs;ys=$ys;gap=$gap;datef=$datef;an=$an;depth=$depth;cs=" + java.net.URLEncoder.encode(cs, "UTF-8") + ";sig=" + java.net.URLEncoder.encode(sig, "UTF-8")
    fun copy(): StudioCfg = parse(enc())

    fun assign(p: StudioCfg) { styleFrom(p); top = p.top; cx = p.cx; sc = p.sc; date = p.date; sig = p.sig; datef = p.datef; depth = p.depth }

    /** Copia solo el estilo (no la posición, escala, firma ni formato de fecha). */
    fun styleFrom(p: StudioCfg) {
        layout = p.layout; wght = p.wght; wdth = p.wdth; rond = p.rond; slnt = p.slnt; fx = p.fx; tr = p.tr; color = p.color
        size = p.size; font = p.font; ol = p.ol; ic = p.ic; c2 = p.c2; glow = p.glow; shadow = p.shadow; cmode = p.cmode; xs = p.xs; ys = p.ys; gap = p.gap; an = p.an; cs = p.cs
    }

    companion object {
        fun parse(s: String?): StudioCfg {
            val c = StudioCfg()
            if (s.isNullOrEmpty()) return c
            for (kv in s.split(";")) {
                val i = kv.indexOf('=')
                if (i < 0) continue
                val k = kv.substring(0, i)
                val v = kv.substring(i + 1)
                try {
                    when (k) {
                        "layout" -> c.layout = v
                        "wght" -> c.wght = v.toInt()
                        "wdth" -> c.wdth = v.toInt()
                        "rond" -> c.rond = v.toInt()
                        "slnt" -> c.slnt = v.toInt()
                        "fx" -> c.fx = v
                        "tr" -> c.tr = v.toInt()
                        "color" -> c.color = v.toInt()
                        "size" -> c.size = v.toInt()
                        "top" -> c.top = v.toFloat()
                        "cx" -> c.cx = v.toFloat()
                        "sc" -> c.sc = v.toFloat()
                        "date" -> c.date = v == "1"
                        "font" -> c.font = v
                        "ol" -> c.ol = v.toInt()
                        "ic" -> c.ic = v.toInt()
                        "c2" -> c.c2 = v.toInt()
                        "glow" -> c.glow = v.toInt()
                        "shadow" -> c.shadow = v.toInt()
                        "cmode" -> c.cmode = v.toInt()
                        "xs" -> c.xs = v.toInt()
                        "ys" -> c.ys = v.toInt()
                        "gap" -> c.gap = v.toInt()
                        "datef" -> c.datef = v.toInt()
                        "an" -> c.an = v.toInt()
                        "depth" -> c.depth = v.toInt()
                        "cs" -> c.cs = java.net.URLDecoder.decode(v, "UTF-8")
                        "sig" -> c.sig = java.net.URLDecoder.decode(v, "UTF-8")
                    }
                } catch (e: Throwable) { RtLog.swallow(e) }
            }
            return c
        }

        fun load(ctx: Context): StudioCfg = parse(ctx.getSharedPreferences("lock", Context.MODE_PRIVATE).getString("sc_cfg", ""))
    }
}

object StudioFont {
    private var tf: Typeface? = null
    private val assets = HashMap<String, Typeface?>()
    const val APP = "dev.romtweaker.app"
    val varFonts = setOf("antonio", "bigshoulders", "bodoni", "caveat", "syne")
    val assetFonts = listOf("anton", "antonio", "bigshoulders", "bodoni", "italiana", "caveat", "dmserif", "syne", "bebas")

    private fun supports(t: Typeface): Boolean {
        val q = Paint()
        q.typeface = t
        return try { q.setFontVariationSettings("'wght' 400,'wdth' 85") } catch (e: Throwable) { false }
    }

    /** Fuentes incluidas en la app (assets/fonts/<nombre>.ttf, solo dígitos). También funciona desde SystemUI. */
    fun asset(ctx: Context, name: String): Typeface? {
        if (assets.containsKey(name)) return assets[name]
        var t: Typeface? = null
        try {
            val am = if (ctx.packageName == APP) ctx.assets else ctx.createPackageContext(APP, 0).assets
            t = Typeface.createFromAsset(am, "fonts/$name.ttf")
        } catch (e: Throwable) { RtLog.swallow(e) }
        assets[name] = t
        return t
    }

    fun get(): Typeface {
        tf?.let { return it }
        var r: Typeface = Typeface.DEFAULT
        var found = false
        for (path in listOf("/system/fonts/GoogleSansFlex-Regular.ttf", "/system_ext/fonts/GoogleSansFlex-Regular.ttf", "/product/fonts/GoogleSansFlex-Regular.ttf")) {
            try {
                val f = File(path)
                if (f.exists()) {
                    val t = Typeface.createFromFile(f)
                    if (supports(t)) { r = t; found = true; break }
                }
            } catch (e: Throwable) { RtLog.swallow(e) }
        }
        if (!found) {
            for (fam in listOf("google-sans-flex-clock", "google-sans-flex", "google-sans-clock", "google-sans", "sans-serif")) {
                val t = Typeface.create(fam, Typeface.NORMAL)
                if (supports(t)) { r = t; break }
            }
        }
        tf = r
        return r
    }
}

object StudioWall {
    private const val FONT_APP = "dev.romtweaker.app"
    private var bmp: Bitmap? = null
    private var hi: Bitmap? = null
    private var tried = false
    private var triedHi = false

    @Volatile private var failAt = 0L
    @Volatile private var failAtHi = 0L

    @Synchronized fun reset() { bmp = null; tried = false; hi = null; triedHi = false; failAt = 0L; failAtHi = 0L }

    @Volatile private var stamp = ""

    /** Mira (con root, es barato) si el archivo del fondo cambió desde la última vez; si cambió, descarta lo cargado para releerlo solo. */
    fun refreshIfChanged(ctx: Context): Boolean {
        val s = try { Root.su("stat -c '%n %s %Y' /data/system/users/0/wallpaper_lock /data/system/users/0/wallpaper 2>/dev/null").second.trim() } catch (e: Throwable) { "" }
        if (s.isEmpty()) return false
        val changed = stamp.isNotEmpty() && s != stamp
        stamp = s
        if (changed) { reset(); RtLog.i("fondo", "el fondo de pantalla cambió: se vuelve a leer") }
        return changed
    }

    fun cached(): Bitmap? = bmp
    fun attempted(): Boolean = tried

    private fun suBytes(su: Array<String>, cmd: String): ByteArray {
        val p = ProcessBuilder(su[0], su[1], cmd).redirectErrorStream(false).start()
        val box = arrayOfNulls<ByteArray>(1)
        val t = Thread { try { box[0] = p.inputStream.readBytes() } catch (e: Throwable) { RtLog.swallow(e) } }
        t.start()
        t.join(15000)
        if (t.isAlive) { try { p.destroyForcibly() } catch (e: Throwable) { RtLog.swallow(e) }; return ByteArray(0) }
        try { p.waitFor() } catch (e: Throwable) { RtLog.swallow(e) }
        return box[0] ?: ByteArray(0)
    }

    /** Dentro de la app: lee el archivo real del fondo con root (la API de Android lo oculta sin permiso de almacenamiento total). */
    private fun wallNames(): List<String> {
        val l = arrayListOf("wallpaper_lock", "wallpaper", "wallpaper_lock_orig", "wallpaper_orig")
        try {
            val t = Root.su("ls /data/system/users/0/").second
            for (n in t.split("\n")) { val x = n.trim(); if (x.startsWith("wallpaper") && !x.endsWith(".xml") && !l.contains(x)) l.add(x) }
        } catch (e: Throwable) { RtLog.swallow(e) }
        return l
    }

    private fun rootLoad(max: Int): Bitmap? {
        for (name in wallNames()) {
            try {
                var bytes: ByteArray? = Rx.bytes("cat /data/system/users/0/$name")
                if (bytes == null) {
                    for (su in listOf(arrayOf("su", "-c"), arrayOf("/data/adb/ksu/bin/su", "-c"), arrayOf("/system/xbin/su", "-c"))) {
                        bytes = try { suBytes(su, "cat /data/system/users/0/$name") } catch (e: Throwable) { null }
                        if (bytes != null && bytes.size >= 2000) break
                    }
                }
                val b0 = bytes ?: continue
                if (b0.size < 2000) continue
                val o = BitmapFactory.Options()
                o.inJustDecodeBounds = true
                BitmapFactory.decodeByteArray(b0, 0, b0.size, o)
                if (o.outWidth <= 0) continue
                var ss = 1
                while (maxOf(o.outWidth, o.outHeight) / ss > max) ss *= 2
                val o2 = BitmapFactory.Options()
                o2.inSampleSize = ss
                val b = BitmapFactory.decodeByteArray(b0, 0, b0.size, o2)
                if (b != null) { RtLog.i("fondo", "fondo leído con root: " + name + " " + b.width + "x" + b.height); return b }
            } catch (e: Throwable) { RtLog.swallow(e) }
        }
        RtLog.w("fondo", "no pude leer el fondo con root")
        return null
    }

    private fun load(ctx: Context, max: Int): Bitmap? {
        var out: Bitmap? = null
        try {
            val pf = java.io.File(ctx.filesDir, "prev_bg.jpg")
            if (pf.exists()) {
                val o = BitmapFactory.Options()
                o.inJustDecodeBounds = true
                BitmapFactory.decodeFile(pf.path, o)
                var ss = 1
                while (maxOf(o.outWidth, o.outHeight) / ss > max) ss *= 2
                val o2 = BitmapFactory.Options()
                o2.inSampleSize = ss
                BitmapFactory.decodeFile(pf.path, o2)?.let { return it }
            }
        } catch (e: Throwable) { RtLog.swallow(e) }
        if (ctx.packageName == FONT_APP) { rootLoad(max)?.let { return it } }
        try {
            val wm = WallpaperManager.getInstance(ctx)
            fun file(which: Int): android.os.ParcelFileDescriptor? = try {
                wm.javaClass.getMethod("getWallpaperFile", Int::class.javaPrimitiveType).invoke(wm, which) as? android.os.ParcelFileDescriptor
            } catch (e: Throwable) { null }
            var pfd = file(WallpaperManager.FLAG_LOCK)
            if (pfd == null) pfd = file(WallpaperManager.FLAG_SYSTEM)
            if (pfd != null) {
                pfd.use {
                    val o = BitmapFactory.Options()
                    o.inJustDecodeBounds = true
                    BitmapFactory.decodeFileDescriptor(it.fileDescriptor, null, o)
                    var ss = 1
                    while (maxOf(o.outWidth, o.outHeight) / ss > max) ss *= 2
                    val o2 = BitmapFactory.Options()
                    o2.inSampleSize = ss
                    out = BitmapFactory.decodeFileDescriptor(it.fileDescriptor, null, o2)
                }
            }
            if (out == null) {
                val d = wm.drawable
                if (d != null && d.intrinsicWidth > 0) {
                    val s = max.toFloat() / maxOf(d.intrinsicWidth, d.intrinsicHeight)
                    val w = maxOf(1, (d.intrinsicWidth * s).toInt())
                    val h = maxOf(1, (d.intrinsicHeight * s).toInt())
                    val b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
                    d.setBounds(0, 0, w, h)
                    d.draw(Canvas(b))
                    out = b
                }
            }
            if (out == null) {
                var d2: android.graphics.drawable.Drawable? = try { wm.builtInDrawable } catch (e: Throwable) { null }
                if (d2 == null) try { d2 = wm.wallpaperInfo?.loadThumbnail(ctx.packageManager) } catch (e: Throwable) { RtLog.swallow(e) }
                if (d2 != null && d2.intrinsicWidth > 0) {
                    val s2 = max.toFloat() / maxOf(d2.intrinsicWidth, d2.intrinsicHeight)
                    val w2 = maxOf(1, (d2.intrinsicWidth * s2).toInt())
                    val h2 = maxOf(1, (d2.intrinsicHeight * s2).toInt())
                    val b2 = Bitmap.createBitmap(w2, h2, Bitmap.Config.ARGB_8888)
                    d2.setBounds(0, 0, w2, h2)
                    d2.draw(Canvas(b2))
                    out = b2
                }
            }
        } catch (e: Throwable) { RtLog.swallow(e) }
        return out
    }

    @Synchronized
    fun get(ctx: Context): Bitmap? {
        if (bmp != null) return bmp
        if (tried && System.currentTimeMillis() - failAt < 8000L) return null
        val b = load(ctx, 600)
        bmp = b
        tried = true
        if (b == null) failAt = System.currentTimeMillis()
        return b
    }

    /** Versión de más resolución (profundidad). */
    @Synchronized
    fun hi(ctx: Context): Bitmap? {
        if (hi != null) return hi
        if (triedHi && System.currentTimeMillis() - failAtHi < 8000L) return null
        val b = load(ctx, 1800)
        hi = b
        triedHi = true
        if (b == null) failAtHi = System.currentTimeMillis()
        return b
    }
}

/** Colores finales del reloj: manual, adaptado al fondo o Material You (colores del sistema). */
object StudioColor {
    private fun hsv(h: Float, s: Float, v: Float): Int = Color.HSVToColor(floatArrayOf(((h % 360f) + 360f) % 360f, s.coerceIn(0f, 1f), v.coerceIn(0f, 1f)))

    private fun sys(ctx: Context, id: Int, fb: Int): Int = try { ctx.resources.getColor(id, null) } catch (e: Throwable) { fb }

    fun wallTone(ctx: Context): Pair<Int, Int> {
        val b = StudioWall.get(ctx) ?: return Pair(Color.WHITE, 0)
        var r = 0L; var g = 0L; var bl = 0L; var n = 0L
        val y0 = (b.height * 0.08f).toInt(); val y1 = (b.height * 0.45f).toInt().coerceAtLeast(y0 + 1)
        val st = maxOf(1, b.width / 24)
        var y = y0
        while (y < y1 && y < b.height) {
            var x = 0
            while (x < b.width) { val p = b.getPixel(x, y); r += Color.red(p); g += Color.green(p); bl += Color.blue(p); n++; x += st }
            y += maxOf(1, (y1 - y0) / 16)
        }
        if (n == 0L) return Pair(Color.WHITE, 0)
        val avg = Color.rgb((r / n).toInt(), (g / n).toInt(), (bl / n).toInt())
        val lum = (0.299 * Color.red(avg) + 0.587 * Color.green(avg) + 0.114 * Color.blue(avg)) / 255.0
        val h = FloatArray(3)
        Color.colorToHSV(avg, h)
        return if (lum > 0.55) Pair(hsv(h[0], minOf(0.55f, h[1] + 0.25f), 0.16f), hsv(h[0] + 22f, minOf(0.6f, h[1] + 0.3f), 0.30f))
        else Pair(hsv(h[0], h[1] * 0.30f, 0.98f), hsv(h[0] + 22f, h[1] * 0.45f + 0.1f, 0.95f))
    }

    /** (color1, color2); color2 == 0 significa sin degradado. */
    fun resolve(ctx: Context, c: StudioCfg): Pair<Int, Int> = when (c.cmode) {
        1 -> wallTone(ctx).let { Pair(it.first, if (c.c2 != 0) it.second else 0) }
        2 -> Pair(sys(ctx, android.R.color.system_accent1_100, c.color), 0)
        3 -> Pair(sys(ctx, android.R.color.system_accent1_200, c.color), sys(ctx, android.R.color.system_accent3_200, c.c2))
        else -> Pair(c.color, c.c2)
    }
}

/** Efecto de render (Cristal / Mezcla / Superposición) sobre cualquier vista (dígitos o reloj Iconify). */
object StudioFx {
    private val blank: Bitmap by lazy { Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888) }
    const val AGSL = DigitsView.AGSL
    /**
     * Liquid glass del reloj (técnica de Kyant0/AndroidLiquidGlass, Apache-2.0, y su demo de reloj de bloqueo):
     * se precalcula la distancia de cada punto al borde del dígito (SDF, en Kotlin, solo al cambiar tamaño u hora).
     * El centro es transparente y deja pasar el fondo; en la banda del borde la luz se dobla (lente con perfil circular),
     * con dispersión de color, vibrancia, un lavado blanco leve, luces finas (arriba-izquierda / abajo-derecha) y sombra exterior.
     * Requiere Android 13+.
     */
    const val GLASS2 = """
        uniform shader inp;
        uniform shader sdf;
        uniform shader wall;
        uniform half4 c1;
        uniform float tr;
        uniform float hasWall;
        uniform float dmax;
        uniform float kstep;
        uniform float amt;

        float3 wl(float2 q, float3 fb) {
            if (hasWall > 0.5) { return float3(wall.eval(q).rgb); }
            return fb;
        }

        half4 main(float2 p) {
            half4 s = inp.eval(p);
            float sa = s.a;
            float d = sdf.eval(p).r * dmax;
            float gx = sdf.eval(p + float2(kstep, 0.0)).r - sdf.eval(p - float2(kstep, 0.0)).r;
            float gy = sdf.eval(p + float2(0.0, kstep)).r - sdf.eval(p - float2(0.0, kstep)).r;
            float2 g = float2(gx, gy);
            float gl = length(g);
            float2 n = float2(0.0, 0.0);
            if (gl > 0.0001) { n = g / gl; }
            float band = max(dmax * 0.67, 1.0);
            float t = clamp(d / band, 0.0, 1.0);
            float x = 1.0 - t;
            float inten = 1.0 - sqrt(max(0.0, 1.0 - x * x));
            float2 o = n * inten * amt;
            float3 fb = float3(c1.rgb) * 0.7;
            float3 col = float3(wl(p + o * 0.88, fb).r, wl(p + o, fb).g, wl(p + o * 1.12, fb).b);
            float lum = dot(col, float3(0.299, 0.587, 0.114));
            col = mix(float3(lum), col, 1.45);
            col = col * (1.06 + 0.10 * inten) + 0.03;
            col = mix(col, float3(c1.rgb), 0.08 + 0.14 * (1.0 - tr));
            float2 L = normalize(float2(-0.6, -0.8));
            float dl = abs(dot(n, L));
            float ring = 1.0 - smoothstep(0.0, 0.32, t);
            float spec = pow(dl, 2.0) * ring;
            float inset = smoothstep(0.30, 0.50, t) * (1.0 - smoothstep(0.50, 0.80, t));
            col = col + float3(1.0) * (0.80 * spec + 0.10 * inset);
            float a = sa * (1.0 - 0.35 * tr);
            float sr = max(2.0, dmax * 0.5);
            float2 sp = p - float2(sr * 0.5, sr * 0.8);
            float sm = inp.eval(sp + float2(sr, 0.0)).a + inp.eval(sp - float2(sr, 0.0)).a
                     + inp.eval(sp + float2(0.0, sr)).a + inp.eval(sp - float2(0.0, sr)).a;
            float sh = (1.0 - sa) * sm * 0.25 * 0.38;
            float outA = a + sh * (1.0 - a);
            return half4(half3(col * a), half(outA));
        }
    """

    private val rsG2 = java.util.WeakHashMap<View, RuntimeShader>()
    private val rsOld = java.util.WeakHashMap<View, RuntimeShader>()
    private var blurSrc: Bitmap? = null
    private var blurOut: Bitmap? = null

    /** Fondo reducido 1/16: al estirarlo con filtro lineal queda desenfocado con una sola lectura. */
    private fun blurred(src: Bitmap): Bitmap {
        val o = blurOut
        if (blurSrc === src && o != null) return o
        val sm = Bitmap.createScaledBitmap(src, maxOf(8, src.width / 16), maxOf(8, src.height / 16), true)
        blurSrc = src
        blurOut = sm
        return sm
    }

    var lastError: String? = null

    fun needs(c: StudioCfg) = c.fx == "glass" || c.fx == "blend" || c.fx == "overlay"

    private class SdfPack(val bmp: Bitmap, val bw: Int, val bh: Int, val dmax: Float)

    /** Dibuja la vista (solo los glifos) a baja resolución y calcula la distancia interior al borde (chamfer 2 pasadas). */
    private fun buildSdf(v: View): SdfPack? {
        val w = v.width
        val h = v.height
        if (w <= 0 || h <= 0) return null
        val sc = minOf(1f, 160f / maxOf(w, h).toFloat())
        val bw = maxOf(4, (w * sc).toInt())
        val bh = maxOf(4, (h * sc).toInt())
        val mask = Bitmap.createBitmap(bw, bh, Bitmap.Config.ARGB_8888)
        val cv = Canvas(mask)
        cv.scale(bw / w.toFloat(), bh / h.toFloat())
        v.draw(cv)
        val px = IntArray(bw * bh)
        mask.getPixels(px, 0, bw, 0, 0, bw, bh)
        mask.recycle()
        val big = 1e6f
        val d = FloatArray(bw * bh)
        for (i in px.indices) d[i] = if ((px[i] ushr 24) >= 128) big else 0f
        val a = 1f
        val b = 1.4142f
        for (y in 0 until bh) {
            for (x in 0 until bw) {
                val i = y * bw + x
                if (d[i] == 0f) continue
                var m = d[i]
                if (x > 0) m = minOf(m, d[i - 1] + a)
                if (y > 0) {
                    m = minOf(m, d[i - bw] + a)
                    if (x > 0) m = minOf(m, d[i - bw - 1] + b)
                    if (x < bw - 1) m = minOf(m, d[i - bw + 1] + b)
                }
                d[i] = m
            }
        }
        for (y in bh - 1 downTo 0) {
            for (x in bw - 1 downTo 0) {
                val i = y * bw + x
                if (d[i] == 0f) continue
                var m = d[i]
                if (x < bw - 1) m = minOf(m, d[i + 1] + a)
                if (y < bh - 1) {
                    m = minOf(m, d[i + bw] + a)
                    if (x < bw - 1) m = minOf(m, d[i + bw + 1] + b)
                    if (x > 0) m = minOf(m, d[i + bw - 1] + b)
                }
                d[i] = m
            }
        }
        var mx = 0f
        for (i in d.indices) { if (d[i] >= big / 2f) d[i] = 0f; if (d[i] > mx) mx = d[i] }
        if (mx < 0.5f) return null
        val out = IntArray(bw * bh)
        for (i in d.indices) out[i] = 0xFF000000.toInt() or ((d[i] / mx * 255f).toInt().coerceIn(0, 255) shl 16)
        val bmp = Bitmap.createBitmap(bw, bh, Bitmap.Config.ARGB_8888)
        bmp.setPixels(out, 0, bw, 0, 0, bw, bh)
        return SdfPack(bmp, bw, bh, mx * (w / bw.toFloat()))
    }

    private fun wallShader(v: View, wb: Bitmap, linear: Boolean): BitmapShader {
        val sh = BitmapShader(wb, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
        if (linear && Build.VERSION.SDK_INT >= 33) { try { sh.setFilterMode(BitmapShader.FILTER_MODE_LINEAR) } catch (e: Throwable) { RtLog.swallow(e) } }
        val loc = IntArray(2)
        v.getLocationOnScreen(loc)
        val dm = v.resources.displayMetrics
        val s = maxOf(dm.widthPixels / wb.width.toFloat(), dm.heightPixels / wb.height.toFloat())
        val mx = Matrix()
        mx.setScale(s, s)
        mx.postTranslate((dm.widthPixels - wb.width * s) / 2f - loc[0], (dm.heightPixels - wb.height * s) / 2f - loc[1])
        sh.setLocalMatrix(mx)
        return sh
    }

    fun apply(v: View, cfg: StudioCfg, c1: Int, c2: Int) {
        if (Build.VERSION.SDK_INT < 33) return
        v.post {
            try {
                if (!needs(cfg)) { v.setRenderEffect(null); return@post }
                if (v.width == 0 || v.height == 0) return@post
                val t = cfg.tr / 100f
                val mode = when (cfg.fx) { "glass" -> 1f; "blend" -> 2f; "overlay" -> 3f; else -> 0f }
                val g2 = mode == 1f
                val pack = if (g2) buildSdf(v) else null
                if (g2 && pack == null) { v.setRenderEffect(null); return@post }
                val rs = (if (g2) rsG2 else rsOld).getOrPut(v) { RuntimeShader(if (g2) GLASS2 else AGSL) }
                var a1 = 1f
                var a2 = 1f
                if (mode == 1f) { a1 = 0.9f * (1f - t) + 0.1f; a2 = 0.5f * (1f - t) + 0.05f }
                val e2 = if (c2 != 0) c2 else c1
                if (!g2) {
                    rs.setFloatUniform("h", v.height.toFloat())
                    rs.setFloatUniform("mode", mode)
                    rs.setFloatUniform("c2", Color.red(e2) / 255f, Color.green(e2) / 255f, Color.blue(e2) / 255f, a2)
                }
                rs.setFloatUniform("tr", t)
                rs.setFloatUniform("c1", Color.red(c1) / 255f, Color.green(c1) / 255f, Color.blue(c1) / 255f, a1)
                val wb = StudioWall.get(v.context)
                rs.setInputShader("wall", wallShader(v, wb ?: blank, g2))
                rs.setFloatUniform("hasWall", if (wb != null) 1f else 0f)
                if (g2 && pack != null) {
                    val sd = BitmapShader(pack.bmp, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
                    if (Build.VERSION.SDK_INT >= 33) { try { sd.setFilterMode(BitmapShader.FILTER_MODE_LINEAR) } catch (e: Throwable) { RtLog.swallow(e) } }
                    val mx = Matrix()
                    mx.setScale(v.width / pack.bw.toFloat(), v.height / pack.bh.toFloat())
                    sd.setLocalMatrix(mx)
                    rs.setInputShader("sdf", sd)
                    rs.setFloatUniform("dmax", pack.dmax)
                    rs.setFloatUniform("kstep", v.width / pack.bw.toFloat())
                    rs.setFloatUniform("amt", pack.dmax * 1.1f + 2f)
                }
                v.setRenderEffect(RenderEffect.createRuntimeShaderEffect(rs, "inp"))
            } catch (e: Throwable) {
                lastError = e.toString()
                try { android.util.Log.w("RomTweaker", "fx: shader no válido, uso sólido: $e") } catch (x: Throwable) { RtLog.swallow(x) }
                try { v.setRenderEffect(null) } catch (x: Throwable) { RtLog.swallow(x) }
            }
        }
    }
}

/** Dibuja solo los dígitos (con el efecto del shader); la fecha va aparte para que no se vea afectada. */
class DigitsView(ctx: Context) : View(ctx) {
    var sample = false
    var cfg = StudioCfg()
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private var hh = "00"
    private var mm = "00"
    private var capH = 0f
    var pad = 0f
        private set
    var rawW = 0f
        private set
    var rawH = 0f
        private set
    private var wk = ""

    private fun words(): Array<String> {
        val cal = StudioTime.now(sample)
        var h = cal.get(Calendar.HOUR_OF_DAY)
        var m = ((cal.get(Calendar.MINUTE) + 2) / 5) * 5
        if (m >= 60) { m = 0; h += 1 }
        if (m > 30) h += 1
        h %= 12
        val names = arrayOf("Doce", "Una", "Dos", "Tres", "Cuatro", "Cinco", "Seis", "Siete", "Ocho", "Nueve", "Diez", "Once")
        val top = if (h == 1) "Es la" else "Son las"
        val bottom = when (m) { 0 -> "en punto"; 5 -> "y cinco"; 10 -> "y diez"; 15 -> "y cuarto"; 20 -> "y veinte"; 25 -> "y veinticinco"; 30 -> "y media"; 35 -> "menos veinticinco"; 40 -> "menos veinte"; 45 -> "menos cuarto"; 50 -> "menos diez"; else -> "menos cinco" }
        return arrayOf(top, names[h], bottom)
    }

    companion object {
        const val AGSL = """
            uniform shader inp;
            uniform shader wall;
            uniform float h;
            uniform half4 c1;
            uniform half4 c2;
            uniform float mode;
            uniform float tr;
            uniform float hasWall;
            half4 main(float2 p) {
                half4 s = inp.eval(p);
                float t = clamp(p.y / h, 0.0, 1.0);
                half4 c = mix(c1, c2, half(t));
                float a = s.a * c.a;
                half3 rgb = c.rgb;
                if (mode > 0.5 && mode < 1.5) {
                    float d = 2.5;
                    float au = inp.eval(p + float2(0.0, -d)).a;
                    float ad = inp.eval(p + float2(0.0, d)).a;
                    float al = inp.eval(p + float2(-d, 0.0)).a;
                    float ar = inp.eval(p + float2(d, 0.0)).a;
                    float rim = clamp(s.a - min(min(au, ad), min(al, ar)), 0.0, 1.0);
                    float top = clamp(s.a - au, 0.0, 1.0);
                    float bot = clamp(s.a - ad, 0.0, 1.0);
                    rgb = rgb + (half3(1.0) - rgb) * half(0.85 * rim * (0.4 + 0.6 * top));
                    rgb = rgb * half(1.0 - 0.35 * bot);
                    a = max(a, rim * 0.8);
                } else if (mode > 1.5 && mode < 2.5) {
                    half3 w = c.rgb;
                    if (hasWall > 0.5) { w = wall.eval(p).rgb; }
                    rgb = half3(clamp(w * 1.3 + half3(0.10), 0.0, 1.0));
                    a = s.a * (1.0 - 0.7 * tr);
                } else if (mode > 2.5) {
                    a = s.a * 0.7 * (1.0 - tr);
                }
                return half4(rgb * a, a);
            }
        """
    }

    private fun px(layout: String = cfg.layout): Float {
        val d = resources.displayMetrics.density
        return cfg.size * d * cfg.sc / 100f * (when (layout) { "stack", "grid", "diag" -> 1f; "col" -> 0.78f; "words" -> 0.5f; else -> 0.55f })
    }

    private fun setup(size: Float) {
        p.reset()
        p.isAntiAlias = true
        p.color = Color.WHITE
        p.textAlign = Paint.Align.CENTER
        p.textSize = size
        val f = cfg.font
        when {
            f == "serif" -> p.typeface = Typeface.create(Typeface.SERIF, cfg.wght.coerceIn(100, 900), false)
            f == "mono" -> p.typeface = Typeface.create(Typeface.MONOSPACE, cfg.wght.coerceIn(100, 900), false)
            f in StudioFont.assetFonts && StudioFont.asset(context, f) != null -> {
                p.typeface = StudioFont.asset(context, f)
                if (f in StudioFont.varFonts) try { p.setFontVariationSettings("'wght' " + cfg.wght) } catch (e: Throwable) { RtLog.swallow(e) }
            }
            else -> {
                p.typeface = StudioFont.get()
                try { p.setFontVariationSettings("'wght' " + cfg.wght + ",'wdth' " + cfg.wdth + ",'ROND' " + cfg.rond + ",'slnt' " + cfg.slnt) } catch (e: Throwable) { RtLog.swallow(e) }
            }
        }
        if (cfg.ol == 1) {
            p.style = Paint.Style.STROKE
            p.strokeWidth = maxOf(2f, size * 0.028f)
            p.strokeJoin = Paint.Join.ROUND
        }
    }

    fun refresh() {
        val cal = StudioTime.now(sample)
        var hr = cal.get(Calendar.HOUR_OF_DAY)
        if (!android.text.format.DateFormat.is24HourFormat(context)) { hr %= 12; if (hr == 0) hr = 12 }
        val a = String.format("%02d", hr)
        val b = String.format("%02d", cal.get(Calendar.MINUTE))
        val w = if (cfg.layout == "words") words().joinToString("|") else ""
        if (a != hh || b != mm || w != wk) { hh = a; mm = b; wk = w; requestLayout(); invalidate() }
    }

    init { refresh() }

    fun inner(): RectF {
        val ix = pad * 0.55f * cfg.xs / 100f
        val iy = pad * 0.55f * cfg.ys / 100f
        return RectF(ix, iy, width - ix, height - iy)
    }

    /** Tamaño natural del marco (sin estirar) de una disposición; sirve para elegir la disposición según la forma del marco. */
    fun natInnerFor(layout: String): FloatArray {
        val d = natDims(layout)
        return floatArrayOf(maxOf(1f, d[0] - 1.1f * d[3]), maxOf(1f, d[1] - 1.1f * d[3]))
    }

    private fun dw(): Float { var w = 0f; for (ch in (hh + mm)) w = maxOf(w, p.measureText(ch.toString())); return w }

    /** Medidas naturales (sin estirar) de una disposición: [ancho, alto, altura de cifra, margen]. */
    private fun natDims(layout: String): FloatArray {
        val size = px(layout)
        setup(size)
        val r = Rect()
        p.getTextBounds("0", 0, 1, r)
        val cap = r.height().toFloat()
        val pd = size * (0.10f + cfg.glow / 100f * 0.22f + cfg.shadow / 100f * 0.06f)
        val g = cfg.gap / 100f
        val w: Float
        val h: Float
        if (layout == "words") {
            val wd = words()
            val sm = size * 0.40f
            p.textSize = sm
            var mw = maxOf(p.measureText(wd[0]), p.measureText(wd[2]))
            p.textSize = size
            mw = maxOf(mw, p.measureText(wd[1]))
            return floatArrayOf(mw + 2 * pd, size * 1.45f + 2 * pd, cap, pd)
        }
        when (layout) {
            "stack" -> { w = maxOf(p.measureText(hh), p.measureText(mm)); h = cap * (2f + g) }
            "col" -> { w = dw(); h = cap * (4f + 3f * g) }
            "grid" -> { w = dw() * 2.3f; h = cap * (2f + g) + cap * 0.32f }
            "diag" -> { w = maxOf(p.measureText(hh), p.measureText(mm)) * 1.65f; h = cap * (2f + g) }
            else -> { w = p.measureText("$hh:$mm"); h = cap }
        }
        return floatArrayOf(w + 2 * pd, h + 2 * pd, cap, pd)
    }

    override fun onMeasure(ws: Int, hs: Int) {
        val d = natDims(cfg.layout)
        rawW = d[0]
        rawH = d[1]
        capH = d[2]
        pad = d[3]
        setMeasuredDimension((rawW * cfg.xs / 100f).toInt() + 1, (rawH * cfg.ys / 100f).toInt() + 1)
    }

    override fun onDraw(c: Canvas) {
        setup(px())
        val cols = StudioColor.resolve(context, cfg)
        val c1 = cols.first
        val c2 = cols.second
        val solid = !StudioFx.needs(cfg)
        if (solid) {
            p.color = c1
            if (c2 != 0) p.shader = LinearGradient(0f, pad, 0f, rawH - pad, c1, c2, Shader.TileMode.CLAMP)
            val sz = p.textSize
            if (cfg.glow > 0) p.setShadowLayer(sz * cfg.glow / 100f * 0.2f + 1f, 0f, 0f, c1)
            else if (cfg.shadow > 0) { val rr = sz * cfg.shadow / 100f * 0.06f + 1f; p.setShadowLayer(rr, 0f, rr * 0.4f, 0x99000000.toInt()) }
        }
        c.save()
        c.translate(width / 2f, 0f)
        c.scale(cfg.xs / 100f, cfg.ys / 100f)
        c.translate(-rawW / 2f, 0f)
        val x = rawW / 2f
        val g = cfg.gap / 100f
        val y1 = pad + capH
        when (cfg.layout) {
            "words" -> {
                val ws = words()
                val sz = p.textSize
                p.textSize = sz * 0.40f
                c.drawText(ws[0], x, pad + sz * 0.34f, p)
                c.drawText(ws[2], x, pad + sz * 1.45f, p)
                p.textSize = sz
                c.drawText(ws[1], x, pad + sz * 1.06f, p)
            }
            "stack" -> {
                c.drawText(hh, x, y1, p)
                c.drawText(mm, x, y1 + capH * (1f + g), p)
            }
            "col" -> {
                val all = hh + mm
                for (i in 0 until 4) c.drawText(all.substring(i, i + 1), x, y1 + i * capH * (1f + g), p)
            }
            "grid" -> {
                val d = dw() * 1.15f
                val x0 = x - d / 2f
                val x1 = x + d / 2f
                c.drawText(hh.substring(0, 1), x0, y1, p)
                c.drawText(hh.substring(1, 2), x1, y1 + capH * 0.32f, p)
                c.drawText(mm.substring(0, 1), x0, y1 + capH * (1f + g), p)
                c.drawText(mm.substring(1, 2), x1, y1 + capH * (1f + g) + capH * 0.32f, p)
            }
            "diag" -> {
                val m = maxOf(p.measureText(hh), p.measureText(mm))
                c.drawText(hh, pad + m / 2f, y1, p)
                c.drawText(mm, rawW - pad - m / 2f, y1 + capH * (1f + g), p)
            }
            else -> c.drawText("$hh:$mm", x, y1, p)
        }
        c.restore()
    }

    fun applyFx() {
        val cols = StudioColor.resolve(context, cfg)
        if (!StudioFx.needs(cfg)) { if (Build.VERSION.SDK_INT >= 31) post { try { setRenderEffect(null) } catch (e: Throwable) { RtLog.swallow(e) } }; return }
        StudioFx.apply(this, cfg, cols.first, cols.second)
    }

    override fun onSizeChanged(w: Int, h: Int, ow: Int, oh: Int) {
        super.onSizeChanged(w, h, ow, oh)
        applyFx()
    }
}

object StudioUnclip {
    fun all(v: View) {
        if (v is ViewGroup) { v.clipChildren = false; v.clipToPadding = false; for (i in 0 until v.childCount) all(v.getChildAt(i)) }
    }
}

/** Reloj de agujas con 12 estilos. */
class AnalogView(ctx: Context) : View(ctx) {
    var sample = false
    var cfg = StudioCfg()
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private var hr = 0f
    private var mi = 0f
    var pad = 0f
        private set

    private fun dia(): Float = cfg.size * resources.displayMetrics.density * cfg.sc / 100f * 1.15f

    fun refresh() {
        val c = StudioTime.now(sample)
        val h = c.get(Calendar.HOUR)
        val m = c.get(Calendar.MINUTE)
        val a = (h + m / 60f) * 30f
        val b = m * 6f
        if (a != hr || b != mi) { hr = a; mi = b; invalidate() }
    }

    fun inner(): RectF = RectF(pad * 0.5f, pad * 0.5f, width - pad * 0.5f, height - pad * 0.5f)

    override fun onMeasure(ws: Int, hs: Int) {
        val d = dia()
        pad = d * (0.06f + cfg.glow / 100f * 0.12f + cfg.shadow / 100f * 0.04f)
        val t = (d + 2 * pad).toInt() + 1
        setMeasuredDimension(t, t)
    }

    private fun pt(cx: Float, cy: Float, a: Float, l: Float): FloatArray {
        val r = Math.toRadians(a.toDouble())
        return floatArrayOf(cx + (Math.sin(r) * l).toFloat(), cy - (Math.cos(r) * l).toFloat())
    }

    private fun line(c: Canvas, cx: Float, cy: Float, a: Float, l0: Float, l1: Float, w: Float) {
        val s = pt(cx, cy, a, l0)
        val e = pt(cx, cy, a, l1)
        p.strokeWidth = w
        c.drawLine(s[0], s[1], e[0], e[1], p)
    }

    override fun onDraw(c: Canvas) {
        val cols = StudioColor.resolve(context, cfg)
        val c1 = cols.first
        val c2 = if (cols.second != 0) cols.second else c1
        val solid = !StudioFx.needs(cfg)
        val d = dia()
        val r = d / 2f
        val cx = width / 2f
        val cy = height / 2f
        p.reset()
        p.isAntiAlias = true
        p.strokeCap = Paint.Cap.ROUND
        p.style = Paint.Style.STROKE
        p.color = c1
        if (solid) {
            if (cfg.glow > 0) p.setShadowLayer(r * cfg.glow / 100f * 0.25f + 1f, 0f, 0f, c1)
            else if (cfg.shadow > 0) { val q = r * cfg.shadow / 100f * 0.08f + 1f; p.setShadowLayer(q, 0f, q * 0.4f, 0x99000000.toInt()) }
        }
        val hand = { a: Float, l: Float, w: Float, col: Int, tail: Float -> p.color = col; line(c, cx, cy, a, -tail * r, l * r, w * r) }
        val dot = { a: Float, rad: Float, sz: Float, col: Int, fill: Boolean ->
            val q = pt(cx, cy, a, rad * r)
            p.color = col
            p.style = if (fill) Paint.Style.FILL else Paint.Style.STROKE
            p.strokeWidth = r * 0.02f
            c.drawCircle(q[0], q[1], sz * r, p)
            p.style = Paint.Style.STROKE
        }
        val txt = { s: String, a: Float, rad: Float, sz: Float, tf: Typeface ->
            val q = pt(cx, cy, a, rad * r)
            val t = Paint(Paint.ANTI_ALIAS_FLAG)
            t.color = c1; t.typeface = tf; t.textSize = sz * r; t.textAlign = Paint.Align.CENTER
            c.drawText(s, q[0], q[1] + t.textSize * 0.35f, t)
        }
        when (cfg.an.coerceIn(1, 12)) {
            1 -> {
                for (i in 0 until 12) { p.color = c1; line(c, cx, cy, i * 30f, 0.88f * r, (if (i % 3 == 0) 0.72f else 0.8f) * r, r * 0.025f) }
                hand(hr, 0.5f, 0.055f, c1, 0f); hand(mi, 0.78f, 0.035f, c2, 0f)
                p.style = Paint.Style.FILL; p.color = c2; c.drawCircle(cx, cy, r * 0.05f, p)
            }
            2 -> {
                p.strokeWidth = r * 0.03f; p.color = c1; c.drawCircle(cx, cy, r * 0.97f, p)
                for (i in 0 until 4) dot(i * 90f, 0.82f, 0.06f, c1, true)
                hand(hr, 0.46f, 0.12f, c1, 0f); hand(mi, 0.72f, 0.08f, c2, 0f)
                p.style = Paint.Style.FILL; p.color = c1; c.drawCircle(cx, cy, r * 0.07f, p)
            }
            3 -> {
                for (i in 0 until 12) dot(i * 30f, 0.88f, if (i % 3 == 0) 0.045f else 0.028f, c1, true)
                hand(hr, 0.48f, 0.05f, c1, 0.08f); hand(mi, 0.72f, 0.03f, c2, 0.08f)
                p.style = Paint.Style.FILL; p.color = c2; c.drawCircle(cx, cy, r * 0.045f, p)
            }
            4 -> {
                val tf = Typeface.create(Typeface.SERIF, Typeface.NORMAL)
                txt("XII", 0f, 0.80f, 0.17f, tf); txt("III", 90f, 0.80f, 0.17f, tf); txt("VI", 180f, 0.80f, 0.17f, tf); txt("IX", 270f, 0.80f, 0.17f, tf)
                for (i in 0 until 12) if (i % 3 != 0) { p.color = c1; line(c, cx, cy, i * 30f, 0.9f * r, 0.84f * r, r * 0.02f) }
                hand(hr, 0.46f, 0.04f, c1, 0.06f); hand(mi, 0.68f, 0.025f, c2, 0.06f)
            }
            5 -> {
                p.style = Paint.Style.FILL
                p.color = (c2 and 0x00FFFFFF) or 0x66000000
                c.drawArc(RectF(cx - r * 0.92f, cy - r * 0.92f, cx + r * 0.92f, cy + r * 0.92f), -90f, mi, true, p)
                p.color = (c1 and 0x00FFFFFF) or 0x55000000
                c.drawArc(RectF(cx - r * 0.5f, cy - r * 0.5f, cx + r * 0.5f, cy + r * 0.5f), -90f, hr, true, p)
                p.style = Paint.Style.STROKE
                hand(hr, 0.5f, 0.04f, c1, 0f); hand(mi, 0.92f, 0.025f, c2, 0f)
            }
            6 -> {
                p.strokeWidth = r * 0.02f; p.color = c1; c.drawCircle(cx, cy, r * 0.97f, p)
                hand(hr, 0.4f, 0.03f, c1, 0f); hand(mi, 0.66f, 0.03f, c2, 0f)
                dot(hr, 0.4f, 0.07f, c1, false); dot(mi, 0.66f + 0.07f, 0.07f, c2, false)
            }
            7 -> {
                hand(hr, 0.34f, 0.06f, c1, 0f); hand(mi, 0.58f, 0.045f, c2, 0f)
                dot(hr, 0.34f, 0.10f, c1, true); dot(mi, 0.58f, 0.075f, c2, true)
                p.style = Paint.Style.FILL; p.color = c1; c.drawCircle(cx, cy, r * 0.05f, p)
            }
            8 -> {
                val tf = StudioFont.get()
                for (i in 1..12) txt(i.toString(), i * 30f, 0.80f, 0.15f, tf)
                hand(hr, 0.5f, 0.03f, c1, 0.05f); hand(mi, 0.66f, 0.02f, c2, 0.05f)
            }
            9 -> {
                for (i in 0 until 60) { p.color = if (i % 5 == 0) c1 else (c1 and 0x00FFFFFF) or 0x88000000.toInt(); line(c, cx, cy, i * 6f, 0.96f * r, (if (i % 5 == 0) 0.84f else 0.9f) * r, r * (if (i % 5 == 0) 0.03f else 0.015f)) }
                hand(hr, 0.5f, 0.05f, c1, 0.1f); hand(mi, 0.78f, 0.03f, c2, 0.1f)
            }
            10 -> {
                p.style = Paint.Style.FILL
                p.shader = LinearGradient(0f, cy - r, 0f, cy + r, c1, c2, Shader.TileMode.CLAMP)
                c.drawCircle(cx, cy, r * 0.97f, p)
                p.shader = null
                p.style = Paint.Style.STROKE
                val dark = 0xFF14161A.toInt()
                hand(hr, 0.48f, 0.07f, dark, 0f); hand(mi, 0.78f, 0.045f, dark, 0f)
                p.style = Paint.Style.FILL; p.color = dark; c.drawCircle(cx, cy, r * 0.055f, p)
            }
            11 -> {
                p.strokeWidth = r * 0.012f
                p.color = (c1 and 0x00FFFFFF) or 0x66000000
                c.drawCircle(cx, cy, r * 0.5f, p); c.drawCircle(cx, cy, r * 0.88f, p)
                dot(hr, 0.5f, 0.10f, c1, true); dot(mi, 0.88f, 0.075f, c2, true)
            }
            else -> {
                for (i in 0 until 4) { p.color = c1; line(c, cx, cy, i * 90f, 0.95f * r, 0.88f * r, r * 0.03f) }
                hand(hr, 0.55f, 0.03f, c1, 0.22f); hand(mi, 0.95f, 0.018f, c2, 0.26f)
                p.strokeWidth = r * 0.015f; c.drawCircle(cx, cy, r * 0.05f, p)
            }
        }
    }

    fun applyFx() {
        val cols = StudioColor.resolve(context, cfg)
        if (!StudioFx.needs(cfg)) { if (Build.VERSION.SDK_INT >= 31) post { try { setRenderEffect(null) } catch (e: Throwable) { RtLog.swallow(e) } }; return }
        StudioFx.apply(this, cfg, cols.first, cols.second)
    }

    override fun onSizeChanged(w: Int, h: Int, ow: Int, oh: Int) { super.onSizeChanged(w, h, ow, oh); applyFx() }
}

/** Sujeto del fondo (recortado) dibujado por encima del reloj. */
class DepthView(ctx: Context) : View(ctx) {
    var wall: Bitmap? = null
    var mask: Bitmap? = null
    private val p = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)
    private val mp = Paint(Paint.FILTER_BITMAP_FLAG)

    init {
        mp.xfermode = android.graphics.PorterDuffXfermode(android.graphics.PorterDuff.Mode.DST_IN)
        mp.colorFilter = android.graphics.ColorMatrixColorFilter(android.graphics.ColorMatrix(floatArrayOf(1f, 0f, 0f, 0f, 0f, 0f, 1f, 0f, 0f, 0f, 0f, 0f, 1f, 0f, 0f, 0f, 0f, 0f, 2.2f, -153f)))
    }

    override fun onDraw(c: Canvas) {
        val w = wall ?: return
        val m = mask ?: return
        val sc = maxOf(width / w.width.toFloat(), height / w.height.toFloat())
        val l = c.saveLayer(0f, 0f, width.toFloat(), height.toFloat(), null)
        c.save()
        c.translate((width - w.width * sc) / 2f, (height - w.height * sc) / 2f)
        c.scale(sc, sc)
        c.drawBitmap(w, 0f, 0f, p)
        c.scale(w.width / m.width.toFloat(), w.height / m.height.toFloat())
        c.drawBitmap(m, 0f, 0f, mp)
        c.restore()
        c.restoreToCount(l)
    }
}

/** Reloj completo: fecha encima + dígitos (o reloj de Iconify) + firma. Se usa igual en el editor y dentro de SystemUI. */
class StudioClock(ctx: Context) : LinearLayout(ctx) {
    /** Hora de ejemplo (05:36, "6 abr") como en la galería de HyperOS. */
    var sample = false
        set(v) { field = v; digits.sample = v; analog.sample = v; custom.sample = v; refreshDate() }
    private val dateTv = TextView(ctx)
    private val sigTv = TextView(ctx)
    val digits = DigitsView(ctx)
    val analog = AnalogView(ctx)
    val custom = CustomClockView(ctx)
    private val holder = FrameLayout(ctx)
    var cfg = StudioCfg()
    private var rcv: BroadcastReceiver? = null
    private var holderKey = ""
    var edit = false
        set(v) { field = v; refreshSig(); invalidate() }
    var hot = false
        set(v) { field = v; invalidate() }
    /** El editor lo activa mientras se arrastra el tirador de la esquina. */
    var resizing = false
        set(v) { field = v; invalidate() }
    var info = ""
    /** Compensa la escala de la vista previa para que la etiqueta de medidas se lea. */
    var uiScale = 1f
    private val op = Paint(Paint.ANTI_ALIAS_FLAG)
    private var cyc = RectF()

    init {
        orientation = VERTICAL
        gravity = Gravity.CENTER_HORIZONTAL
        clipChildren = false
        clipToPadding = false
        setWillNotDraw(false)
        dateTv.includeFontPadding = false
        dateTv.typeface = StudioFont.get()
        sigTv.includeFontPadding = false
        sigTv.typeface = StudioFont.get()
        addView(dateTv, LayoutParams(-2, -2))
        addView(digits, LayoutParams(-2, -2))
        addView(analog, LayoutParams(-2, -2))
        analog.visibility = GONE
        addView(custom, LayoutParams(-2, -2))
        custom.visibility = GONE
        addView(holder, LayoutParams(-2, -2))
        addView(sigTv, LayoutParams(-2, -2))
        holder.visibility = GONE
        holder.clipChildren = false
    }

    private fun cap(s: String): String = if (s.isEmpty()) s else s.substring(0, 1).uppercase() + s.substring(1)

    fun refreshDate() {
        val f = when (cfg.datef) { 1 -> "d 'de' MMMM"; 2 -> "EEEE d"; 3 -> "d/M/yyyy"; 4 -> "EEEE"; 5 -> "d MMM"; else -> "EEE, d 'de' MMM" }
        dateTv.text = cap(android.text.format.DateFormat.format(f, StudioTime.now(sample)).toString())
    }

    private fun refreshSig() {
        val show = cfg.sig.isNotEmpty() || edit
        sigTv.visibility = if (show) VISIBLE else GONE
        sigTv.text = if (cfg.sig.isNotEmpty()) cfg.sig else "Toca para añadir firma"
        sigTv.alpha = if (cfg.sig.isNotEmpty()) 1f else 0.55f
    }

    private fun cap2(s: String): String {
        val sb = StringBuilder(s.length)
        var up = true
        for (ch in s) { sb.append(if (up && ch.isLetter()) ch.uppercaseChar() else ch); up = ch.isWhitespace() || ch == '\n' }
        return sb.toString()
    }
    private fun titleAll(v: View) {
        if (v is TextView) {
            val fix = { t: TextView -> val s = t.text?.toString() ?: ""; if (s.isNotEmpty()) { val u = cap2(s); if (u != s) t.text = u } }
            fix(v)
            v.addTextChangedListener(object : android.text.TextWatcher {
                override fun beforeTextChanged(a: CharSequence?, b: Int, c: Int, d: Int) {}
                override fun onTextChanged(a: CharSequence?, b: Int, c: Int, d: Int) {}
                override fun afterTextChanged(e: android.text.Editable?) { fix(v) }
            })
        }
        if (v is ViewGroup) for (i in 0 until v.childCount) titleAll(v.getChildAt(i))
    }

    private fun tintAll(v: View, col: Int, glow: Float) {
        if (v is TextView) { v.setTextColor(col); if (glow > 0f) v.setShadowLayer(glow, 0f, 0f, col) else v.setShadowLayer(0f, 0f, 0f, 0) }
        if (v is ImageView) try { v.setColorFilter(col) } catch (e: Throwable) { RtLog.swallow(e) }
        if (v is ViewGroup) for (i in 0 until v.childCount) tintAll(v.getChildAt(i), col, glow)
    }

    private fun buildHolder(c: StudioCfg) {
        holder.removeAllViews()
        holderKey = "" + c.ic
        try {
            val pkg = if (context.packageName == StudioFont.APP) context else context.createPackageContext(StudioFont.APP, Context.CONTEXT_INCLUDE_CODE or Context.CONTEXT_IGNORE_SECURITY)
            val id = pkg.resources.getIdentifier("preview_lockscreen_clock_" + c.ic, "layout", StudioFont.APP)
            if (id == 0) return
            val v = android.view.LayoutInflater.from(pkg).inflate(id, null)
            if (c.ic != 10) titleAll(v)
            StudioUnclip.all(v)
            holder.addView(v, FrameLayout.LayoutParams(-2, -2))
        } catch (e: Throwable) { try { android.util.Log.w("RomTweaker", "ic: holder $e") } catch (x: Throwable) { RtLog.swallow(x) } }
    }

    fun applyConfig(c: StudioCfg) {
        cfg = c
        digits.cfg = c
        val cols = StudioColor.resolve(context, c)
        val ic = c.ic > 0
        val cu = !ic && c.layout == "custom" && c.cs.isNotEmpty()
        val an = !ic && !cu && c.layout == "analog"
        analog.cfg = c
        custom.cfg = c
        custom.setSpec(c.cs)
        custom.visibility = if (cu) VISIBLE else GONE
        digits.visibility = if (ic || an || cu) GONE else VISIBLE
        analog.visibility = if (an) VISIBLE else GONE
        holder.visibility = if (ic) VISIBLE else GONE
        dateTv.visibility = if (c.date && !ic && !cu) VISIBLE else GONE
        dateTv.setTextColor(cols.first)
        dateTv.setTextSize(TypedValue.COMPLEX_UNIT_DIP, (c.size * c.sc / 100f * 0.10f).coerceIn(11f, 44f))
        try { dateTv.fontVariationSettings = "'wght' 500" } catch (e: Throwable) { RtLog.swallow(e) }
        sigTv.setTextColor(cols.first)
        sigTv.setTextSize(TypedValue.COMPLEX_UNIT_DIP, (c.size * c.sc / 100f * 0.085f).coerceIn(10f, 36f))
        refreshSig()
        refreshDate()
        if (ic) {
            if (holderKey != "" + c.ic || holder.childCount == 0) buildHolder(c)
            val k = (c.sc / 100f) * (c.size / 170f)
            holder.pivotX = holder.width / 2f
            holder.pivotY = 0f
            holder.scaleX = k * c.xs / 100f
            holder.scaleY = k * c.ys / 100f
            if (c.cmode != 5 && holder.childCount > 0) tintAll(holder, cols.first, c.glow / 100f * 18f * resources.displayMetrics.density)
            StudioFx.apply(holder, c, cols.first, cols.second)
        } else if (cu) {
            custom.refresh()
            custom.requestLayout()
            custom.invalidate()
            custom.applyFx()
        } else if (an) {
            analog.refresh()
            analog.requestLayout()
            analog.invalidate()
            analog.applyFx()
        } else {
            digits.refresh()
            digits.requestLayout()
            digits.invalidate()
            digits.applyFx()
        }
        invalidate()
    }

    fun applyCfg(s: String) = applyConfig(StudioCfg.parse(s))

    // ----- modo edición: contornos como en HyperOS -----
    fun cycleHit(x: Float, y: Float): Boolean = edit && cyc.contains(x, y)
    fun sigHit(x: Float, y: Float): Boolean = edit && sigTv.visibility == VISIBLE && x >= sigTv.left - 20 && x <= sigTv.right + 20 && y >= sigTv.top - 20 && y <= sigTv.bottom + 20
    fun dateHit(x: Float, y: Float): Boolean = edit && dateTv.visibility == VISIBLE && x >= dateTv.left - 20 && x <= dateTv.right + 20 && y >= dateTv.top - 20 && y <= dateTv.bottom + 20

    /** Rectángulo del marco del reloj (en coordenadas del propio reloj): el mismo que se dibuja en el editor. */
    fun frame(): RectF {
        val d = resources.displayMetrics.density
        val r = RectF()
        if (cfg.ic > 0) {
            val kx = holder.scaleX
            val ky = holder.scaleY
            r.set(holder.left + holder.width * (1 - kx) / 2f, holder.top.toFloat(), holder.right - holder.width * (1 - kx) / 2f, holder.top + holder.height * ky)
            r.inset(-6 * d, -6 * d)
        } else if (custom.visibility == VISIBLE) {
            val i = custom.inner()
            r.set(custom.left + i.left, custom.top + i.top, custom.left + i.right, custom.top + i.bottom)
        } else if (analog.visibility == VISIBLE) {
            val i = analog.inner()
            r.set(analog.left + i.left, analog.top + i.top, analog.left + i.right, analog.top + i.bottom)
        } else {
            val i = digits.inner()
            r.set(digits.left + i.left, digits.top + i.top, digits.left + i.right, digits.top + i.bottom)
        }
        return r
    }

    private var ha = 0f
    private var ra = 0f
    private var lastInfo = ""
    private val argb = android.animation.ArgbEvaluator()

    override fun dispatchDraw(c: Canvas) {
        super.dispatchDraw(c)
        if (!edit) return
        val d = resources.displayMetrics.density
        val tH = if (hot) 1f else 0f
        val tR = if (resizing) 1f else 0f
        var more = false
        ha += (tH - ha) * 0.28f
        ra += (tR - ra) * 0.28f
        if (kotlin.math.abs(tH - ha) > 0.01f) more = true else ha = tH
        if (kotlin.math.abs(tR - ra) > 0.01f) more = true else ra = tR
        if (info.isNotEmpty()) lastInfo = info
        op.style = Paint.Style.STROKE
        op.strokeWidth = (1.4f + 1.0f * ha) * d
        val c1 = argb.evaluate(ha, 0xB3FFFFFF.toInt(), 0xFFFFFFFF.toInt()) as Int
        op.color = argb.evaluate(ra, c1, 0xFF3D8BFF.toInt()) as Int
        val r = frame()
        c.drawRoundRect(r, 16 * d, 16 * d, op)
        if (dateTv.visibility == VISIBLE) {
            val q = RectF(dateTv.left - 12 * d, dateTv.top - 4 * d, dateTv.right + 12 * d, dateTv.bottom + 4 * d)
            c.drawRoundRect(q, q.height() / 2f, q.height() / 2f, op)
        }
        if (sigTv.visibility == VISIBLE) {
            val q = RectF(sigTv.left - 12 * d, sigTv.top - 4 * d, sigTv.right + 12 * d, sigTv.bottom + 4 * d)
            c.drawRoundRect(q, q.height() / 2f, q.height() / 2f, op)
        }
        // tirador de la esquina inferior derecha (como en HyperOS 4): arrástralo para cambiar ancho y alto; un toque cambia la disposición
        val rr = 16 * d
        val kk = 1f + 0.25f * ra
        cyc.set(r.right - 32 * d, r.bottom - 32 * d, r.right + 16 * d, r.bottom + 16 * d)
        val ga = RectF(r.right - 2 * rr * kk, r.bottom - 2 * rr * kk, r.right, r.bottom)
        val hp = Paint(Paint.ANTI_ALIAS_FLAG)
        hp.style = Paint.Style.STROKE
        hp.strokeCap = Paint.Cap.ROUND
        hp.strokeWidth = (4.8f + 1.2f * ra) * d
        hp.color = 0x55000000
        c.drawArc(ga, 0f, 90f, false, hp)
        hp.strokeWidth = (3.2f + 0.6f * ra) * d
        hp.color = 0xFFFFFFFF.toInt()
        c.drawArc(ga, 0f, 90f, false, hp)
        // etiqueta de medidas: píldora en el centro del marco (no tapa la fecha ni la firma), con fundido
        if (ra > 0.02f && lastInfo.isNotEmpty()) {
            val tp = Paint(Paint.ANTI_ALIAS_FLAG)
            tp.textSize = 12 * d * uiScale
            tp.color = android.graphics.Color.argb((255 * ra).toInt(), 255, 255, 255)
            tp.textAlign = Paint.Align.CENTER
            val tw = tp.measureText(lastInfo)
            val mx = (r.left + r.right) / 2f
            val my = (r.top + r.bottom) / 2f
            val u = uiScale
            val pb = Paint(Paint.ANTI_ALIAS_FLAG)
            pb.color = android.graphics.Color.argb((170 * ra).toInt(), 0, 0, 0)
            c.drawRoundRect(RectF(mx - tw / 2f - 10 * d * u, my - 12 * d * u, mx + tw / 2f + 10 * d * u, my + 12 * d * u), 12 * d * u, 12 * d * u, pb)
            c.drawText(lastInfo, mx, my + 4 * d * u, tp)
        }
        if (more) postInvalidateOnAnimation()
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        val r = object : BroadcastReceiver() {
            override fun onReceive(c: Context?, i: Intent?) { refreshDate(); digits.refresh(); analog.refresh(); custom.refresh() }
        }
        rcv = r
        val f = IntentFilter()
        f.addAction(Intent.ACTION_TIME_TICK)
        f.addAction(Intent.ACTION_TIME_CHANGED)
        f.addAction(Intent.ACTION_TIMEZONE_CHANGED)
        try { context.registerReceiver(r, f) } catch (e: Throwable) { RtLog.swallow(e) }
        refreshDate()
        if (cfg.ic > 0 || cfg.layout == "analog" || cfg.layout == "custom") applyConfig(cfg) else { digits.refresh(); digits.applyFx() }
    }

    override fun onDetachedFromWindow() {
        rcv?.let { try { context.unregisterReceiver(it) } catch (e: Throwable) { RtLog.swallow(e) } }
        rcv = null
        super.onDetachedFromWindow()
    }
}
