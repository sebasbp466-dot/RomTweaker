package dev.romtweaker.app.xp

import android.content.Context
import android.content.SharedPreferences
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.RenderEffect
import android.text.Editable
import android.text.TextWatcher
import android.util.Log
import android.util.TypedValue
import android.view.Choreographer
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.TextView
import io.github.libxposed.api.XposedModule
import java.lang.ref.WeakReference

/** Relojes de Iconify en la pantalla de bloqueo real: oculta el reloj de serie e inyecta el layout en keyguard_root_view. Las notificaciones se anclan debajo. */
object IcModule {
    private const val TAG = "RomTweaker"
    private const val APP = "dev.romtweaker.app"
    private const val BASE = "com.android.systemui.shared.clocks.view.FlexClock"
    private const val SECT = "com.android.systemui.keyguard.ui.view.layout.sections."
    private var cont: WeakReference<FrameLayout>? = null
    private var rootRef: WeakReference<ViewGroup>? = null
    private var contKey = ""
    private var building = false
    private var lastView: WeakReference<View>? = null
    private var listener: SharedPreferences.OnSharedPreferenceChangeListener? = null
    private var errs = 0
    private val stock = java.util.WeakHashMap<View, Boolean>()
    private var mirroring = false
    private var depthRef: WeakReference<View>? = null
    private var kgRef: WeakReference<View>? = null
    private var lpHooked = false
    private var snapped = false
    private val savedTop = HashMap<Int, IntArray>()
    private val ANCH = listOf("nssl_placeholder", "aod_notification_icon_container")
    private var wId = 0
    private var wIdAt = 0L

    private fun find(c0: Class<*>?, name: String): java.lang.reflect.Method? {
        var c = c0
        while (c != null) {
            val m = try { c.getDeclaredMethod(name, android.graphics.Canvas::class.java) } catch (e: Throwable) { null }
            if (m != null) return m
            c = c.superclass
        }
        return null
    }

    private var lastLp = 0L
    private var lpNoteAt = 0L

    /** Apunta (como mucho cada 3 s) por qué una pulsación se acepta o se ignora: sirve para diagnosticar ROMs. */
    private fun lpNote(x: XposedModule, msg: String) {
        val t = android.os.SystemClock.uptimeMillis()
        if (t - lpNoteAt < 3000L) return
        lpNoteAt = t
        Ev.info(x, TAG, "lp: " + msg)
    }

    /** Abre la galería de estilos sobre la pantalla de bloqueo (sin abrir la app). */
    fun launchGallery(x: XposedModule): Boolean {
        return try {
            val now = System.currentTimeMillis()
            if (now - lastLp < 1500) return true
            lastLp = now
            val app = Class.forName("android.app.ActivityThread").getMethod("currentApplication").invoke(null) as android.app.Application
            val i = android.content.Intent().setClassName("dev.romtweaker.app", "dev.romtweaker.app.LockGalleryActivity")
                .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK or android.content.Intent.FLAG_ACTIVITY_CLEAR_TOP)
            val opt = android.app.ActivityOptions.makeCustomAnimation(app, 0, 0).toBundle()
            app.startActivity(i, opt)
            Ev.info(x, TAG, "lp: galería lanzada")
            true
        } catch (e: Throwable) {
            Ev.warn(x, TAG, "lp: fallo al lanzar " + Log.getStackTraceString(e))
            false
        }
    }

    private var lastWarm = 0L

    /** Despierta el proceso de la app mientras el dedo sigue pulsando, para que la galería abra sin esperar (arranque en frío). */
    private fun prewarm(ctx: android.content.Context) {
        try {
            val now = android.os.SystemClock.elapsedRealtime()
            if (now - lastWarm < 20000L) return
            lastWarm = now
            ctx.sendBroadcast(android.content.Intent("dev.romtweaker.app.PREWARM").setClassName("dev.romtweaker.app", "dev.romtweaker.app.ModuleEventReceiver"))
        } catch (e: Throwable) { Ev.swallow(e) }
    }

    private var lpRun: Runnable? = null
    private var lpX = 0f
    private var lpY = 0f
    private var lpSeen = false
    private var lpPress: Runnable? = null
    private var lpKg: View? = null

    /** Detecta nosotros la pulsación larga sobre la ventana del bloqueo (Lineage no dispara onLongPress). */
    fun installTouch(x: XposedModule, prefs: SharedPreferences?) {
        try {
            val m = ViewGroup::class.java.getDeclaredMethod("dispatchTouchEvent", android.view.MotionEvent::class.java)
            x.hook(m).intercept { chain ->
                try {
                    val v = chain.thisObject as? ViewGroup
                    if (v != null && v.parent != null && v.parent.javaClass.name == "android.view.ViewRootImpl" &&
                        prefs?.getBoolean("lp_on", true) == true) {
                        val ev = chain.getArg(0) as android.view.MotionEvent
                        lpTouch(x, v, ev)
                    }
                } catch (e: Throwable) {
                    if (errs++ < 5) Ev.warn(x, TAG, "lp: error touch " + Log.getStackTraceString(e))
                }
                chain.proceed()
            }
            Ev.info(x, TAG, "lp: detector de toque instalado")
        } catch (e: Throwable) {
            Ev.warn(x, TAG, "lp: no pude instalar el detector " + Log.getStackTraceString(e))
        }
    }

    private fun lpTouch(x: XposedModule, v: ViewGroup, ev: android.view.MotionEvent) {
        val act = ev.actionMasked
        if (act == android.view.MotionEvent.ACTION_DOWN) {
            lpRun?.let { v.removeCallbacks(it) }
            lpRun = null
            lpPress?.let { v.removeCallbacks(it) }
            lpPress = null
            val id = v.resources.getIdentifier("keyguard_root_view", "id", v.context.packageName)
            if (id == 0 || v.findViewById<View>(id) == null) return
            val kg = v.context.getSystemService(android.app.KeyguardManager::class.java)
            if (kg == null || !kg.isKeyguardLocked) return
            if (!lpSeen) { lpSeen = true; Ev.info(x, TAG, "lp: bloqueo detectado, esperando pulsación larga" + (if (lpHooked) " (la detecta el sistema)" else "")) }
            kgRef = WeakReference(v.findViewById<View>(id))
            if (overNotification(v, ev)) { lpNote(x, "toque sobre una notificación: no cuenta"); return }
            val h = v.height.toFloat()
            if (ev.y < h * 0.10f || ev.y > h * 0.82f) { lpNote(x, "toque fuera de la zona útil (y=" + ev.y.toInt() + " de " + v.height + ")"); return }
            lpX = ev.x; lpY = ev.y
            lpKg = v.findViewById<View>(id)
            prewarm(v.context)
            val r = Runnable {
                lpRun = null
                v.performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS)
                launchGallery(x)
            }
            lpRun = r
            v.postDelayed(r, 560)
            lpNote(x, "pulsación armada (560 ms)")
        } else if (lpRun != null) {
            val slop = android.view.ViewConfiguration.get(v.context).scaledTouchSlop * 1.5f
            val cancel = when (act) {
                android.view.MotionEvent.ACTION_MOVE -> Math.abs(ev.x - lpX) > slop || Math.abs(ev.y - lpY) > slop
                android.view.MotionEvent.ACTION_POINTER_DOWN, android.view.MotionEvent.ACTION_UP, android.view.MotionEvent.ACTION_CANCEL -> true
                else -> false
            }
            if (cancel) {
                lpRun?.let { v.removeCallbacks(it) }; lpRun = null
                lpPress?.let { v.removeCallbacks(it) }; lpPress = null
            }
        }
    }

    fun installLongPress(x: XposedModule, cl: ClassLoader, prefs: SharedPreferences?) {
        try {
            var n = 0
            for (cn in listOf("com.android.systemui.keyguard.domain.interactor.KeyguardTouchHandlingInteractor")) {
                val k = try { Class.forName(cn, false, cl) } catch (e: Throwable) { null } ?: continue
                for (m in k.declaredMethods) {
                    if (m.name != "onLongPress") continue
                    x.hook(m).intercept { chain ->
                        if (prefs?.getBoolean("lp_on", true) == true && launchGallery(x)) null else chain.proceed()
                    }
                    n++
                }
            }
            lpHooked = n > 0
            Ev.info(x, TAG, "lp: onLongPress enganchado en $n métodos")
        } catch (e: Throwable) {
            Ev.warn(x, TAG, "lp: error " + Log.getStackTraceString(e))
        }
    }

    fun install(x: XposedModule, cl: ClassLoader, prefs: SharedPreferences?) {
        installLongPress(x, cl, prefs)
        installTouch(x, prefs)
        try {
            val grp = try { Class.forName(BASE + "ViewGroup", false, cl) } catch (e: Throwable) { null }
            val txt = try { Class.forName(BASE + "TextView", false, cl) } catch (e: Throwable) { null }
            val done = HashSet<java.lang.reflect.Method>()
            val list = ArrayList<java.lang.reflect.Method>()
            find(grp, "dispatchDraw")?.let { if (done.add(it)) list.add(it) }
            find(txt, "onDraw")?.let { if (done.add(it)) list.add(it) }
            if (list.isEmpty()) { Ev.warn(x, TAG, "ic: sin clases FlexClock"); return }
            for (mm in list) {
                x.hook(mm).intercept { chain ->
                    val v = chain.thisObject as? View
                    if (v == null || !v.javaClass.name.startsWith(BASE)) {
                        chain.proceed()
                    } else {
                        lastView = WeakReference(v)
                        if (!stock.containsKey(v)) stock[v] = true
                        val on = prefs?.getBoolean("ic_on", false) ?: false
                        var hide = false
                        try { hide = handle(x, v, prefs, on) } catch (e: Throwable) {
                            if (errs++ < 5) Ev.warn(x, TAG, "ic: error " + Log.getStackTraceString(e))
                        }
                        if (hide) null else chain.proceed()
                    }
                }
            }
            // Cuando el sistema recalcula las posiciones de las notificaciones, volvemos a anclarlas bajo el reloj.
            for (sn in listOf("DefaultNotificationStackScrollLayoutSection", "AodNotificationIconsSection")) {
                try {
                    val k = Class.forName(SECT + sn, false, cl)
                    val m = k.declaredMethods.firstOrNull { it.name == "applyConstraints" } ?: continue
                    x.hook(m).intercept { chain ->
                        val r = chain.proceed()
                        try {
                            val root = rootRef?.get()
                            val c = cont?.get()
                            if (root != null && c != null && c.parent === root) root.post { try { if (!anchored(root, c.id)) anchor(root, c.id) } catch (e: Throwable) { Ev.swallow(e) } }
                        } catch (e: Throwable) { Ev.swallow(e) }
                        r
                    }
                    Ev.info(x, TAG, "ic: ancla de notificaciones en $sn")
                } catch (e: Throwable) { Ev.info(x, TAG, "ic: sin $sn en esta ROM") }
            }
            val l = SharedPreferences.OnSharedPreferenceChangeListener { _, k ->
                if (k != null && (k.startsWith("ic_") || k.startsWith("sc_") || k == "depth_mask" || k == "sticker")) lastView?.get()?.let { v -> v.post { try { v.invalidate(); (v.parent as? View)?.invalidate() } catch (e: Throwable) { Ev.swallow(e) } } }
            }
            listener = l
            prefs?.registerOnSharedPreferenceChangeListener(l)
            Ev.info(x, TAG, "ic: instalado (" + list.size + " hooks)")
        } catch (e: Throwable) { Ev.warn(x, TAG, "ic: fallo instalando " + e) }
    }

    private fun root(v: View): ViewGroup? {
        var p: android.view.ViewParent? = v.parent
        while (p != null) {
            val pv = p as? View ?: return null
            if (pv.id != View.NO_ID) {
                val n = try { v.resources.getResourceEntryName(pv.id) } catch (e: Throwable) { "" }
                if (n == "keyguard_root_view") return pv as? ViewGroup
            }
            p = pv.parent
        }
        return null
    }

    private fun blank(): RenderEffect = RenderEffect.createColorFilterEffect(ColorMatrixColorFilter(ColorMatrix(FloatArray(20))))

    /** devuelve true si hay que NO dibujar el reloj de serie */
    private fun handle(x: XposedModule, v: View, prefs: SharedPreferences?, on: Boolean): Boolean {
        val cur = cont?.get()
        val sc = prefs?.getBoolean("sc_on", false) ?: false
        if (!on && !sc) {
            if (cur != null) {
                cont = null; contKey = ""
                depthRef?.get()?.let { dv -> v.post { try { (dv.parent as? ViewGroup)?.removeView(dv) } catch (e: Throwable) { Ev.swallow(e) } } }; depthRef = null
                v.post { try { val r = cur.parent as? ViewGroup; r?.removeView(cur); r?.let { restoreAnchors(it); hideDate(it, false); it.requestLayout() } } catch (e: Throwable) { Ev.swallow(e) } }
            }
            return false
        }
        fun gi(k: String, d: Int) = (prefs?.getString(k, d.toString()) ?: d.toString()).toIntOrNull() ?: d
        val n = gi("ic_style", 1)
        val top = gi("ic_top", 100)
        val bot = gi("ic_bottom", 40)
        val scl = gi("ic_scale", 100)
        val hd = prefs?.getBoolean("ic_date", true) ?: true
        val scCfg = if (sc) (prefs?.getString("sc_cfg", "") ?: "") else ""
        val dmask = if (sc) (prefs?.getString("depth_mask", "") ?: "") else ""
        val stk = if (sc) (prefs?.getString("sticker", "") ?: "") else ""
        if (stk != dev.romtweaker.app.StudioSticker.b64) dev.romtweaker.app.StudioSticker.b64 = stk
        val wid = wallId(v.context)
        val key = if (sc) "S|$scCfg|${dmask.length}|${stk.length}|$wid" else "$n|$top|$bot|$scl|$hd"
        val rr = root(v)
        val healthy = cur != null && cur.isAttachedToWindow && key == contKey && cur.parent === rr && cur.childCount > 0 && cur.visibility == View.VISIBLE &&
            (cur.width > 0 || !cur.isLaidOut) && (cur.getChildAt(0)?.let { it.width > 0 || !it.isLaidOut } ?: false)
        if (healthy) {
            startMirror(cur!!)
            if (!snapped) { snapped = true; v.postDelayed({ snap("primer bloqueo sano", false) }, 3000L) }
            return true
        }
        if (cur != null && cur.isAttachedToWindow && key == contKey && cur.parent === rr) {
            // contenedor roto: se repara y, mientras tanto, se deja dibujar el reloj de serie
            Ev.info(x, TAG, "ic: reparando contenedor w=" + cur.width + " h=" + cur.height + " hijos=" + cur.childCount + " a=" + cur.alpha)
            cur.visibility = View.VISIBLE; cur.alpha = 1f
            contKey = ""
        }
        if (building) return false
        val r = root(v) ?: return false
        building = true
        v.post {
            try { build(x, r, cur, n, top, bot, scl, if (sc) true else hd, key, if (sc) scCfg else null, dmask) }
            catch (e: Throwable) { contKey = ""; hideDate(r, false); Ev.warn(x, TAG, "ic: build " + Log.getStackTraceString(e)) }
            finally { building = false }
            v.invalidate()
        }
        return false
    }

    /** Copia la transparencia y el desplazamiento del reloj de serie (que anima SystemUI) al nuestro, fotograma a fotograma. */
    private fun startMirror(c: FrameLayout) {
        if (mirroring) return
        mirroring = true
        var idle = 0
        val cb = object : Choreographer.FrameCallback {
            override fun doFrame(t: Long) {
                try {
                    val cc = cont?.get()
                    val r = rootRef?.get()
                    if (cc == null || r == null || !cc.isAttachedToWindow) { mirroring = false; return }
                    if (!r.isShown) { mirroring = false; return }
                    var best = -1f
                    var bty = 0f
                    for (e in stock.entries) {
                        val sv = e.key
                        if (!sv.isAttachedToWindow || !sv.isShown) continue
                        var a = 1f
                        var ty = 0f
                        var p: View? = sv
                        var d = 0
                        while (p != null && p !== r && d < 10) { a *= p.alpha; ty += p.translationY; p = p.parent as? View; d++ }
                        if (a > best) { best = a; bty = ty }
                    }
                    if (best >= 0f) {
                        idle = 0
                        if (cc.alpha != best) cc.alpha = best
                        depthRef?.get()?.let { dv -> if (dv.alpha != best) dv.alpha = best }
                        if (cc.translationY != bty) cc.translationY = bty
                    } else if (++idle > 20) {
                        // sin reloj de serie visible: nunca dejar el nuestro invisible por un valor viejo
                        if (cc.alpha != 1f) cc.alpha = 1f
                        depthRef?.get()?.alpha = 1f
                        if (cc.translationY != 0f) cc.translationY = 0f
                        idle = 0
                    }
                    Choreographer.getInstance().postFrameCallback(this)
                } catch (e: Throwable) { mirroring = false }
            }
        }
        Choreographer.getInstance().postFrameCallback(cb)
    }

    private fun dateView(r: ViewGroup): View? {
        val id = r.resources.getIdentifier("keyguard_slice_view", "id", r.context.packageName)
        return if (id != 0) r.findViewById(id) else null
    }
    private fun hideDate(r: ViewGroup, hide: Boolean) { try { dateView(r)?.setRenderEffect(if (hide) blank() else null) } catch (e: Throwable) { Ev.swallow(e) } }

    private fun cap(s: String): String {
        val sb = StringBuilder(s.length)
        var up = true
        for (ch in s) { sb.append(if (up && ch.isLetter()) ch.uppercaseChar() else ch); up = ch.isWhitespace() || ch == '\n' }
        return sb.toString()
    }
    private fun titleAll(v: View) {
        if (v is TextView) {
            val fix = { t: TextView -> val s = t.text?.toString() ?: ""; if (s.isNotEmpty()) { val u = cap(s); if (u != s) t.text = u } }
            fix(v)
            v.addTextChangedListener(object : TextWatcher {
                override fun beforeTextChanged(a: CharSequence?, b: Int, c: Int, d: Int) {}
                override fun onTextChanged(a: CharSequence?, b: Int, c: Int, d: Int) {}
                override fun afterTextChanged(e: Editable?) { fix(v) }
            })
        }
        if (v is ViewGroup) for (i in 0 until v.childCount) titleAll(v.getChildAt(i))
    }
    private fun scaleText(v: View, f: Float) {
        if (v is TextView) v.setTextSize(TypedValue.COMPLEX_UNIT_PX, v.textSize * f)
        if (v is ViewGroup) for (i in 0 until v.childCount) scaleText(v.getChildAt(i), f)
    }

    private fun build(x: XposedModule, r: ViewGroup, cur: FrameLayout?, n: Int, top: Int, bot: Int, sc: Int, hd: Boolean, key: String, studio: String?, dmask: String = "") {
        val ctx = r.context
        val d = ctx.resources.displayMetrics.density
        val inflated: View
        val ml = FrameLayout.LayoutParams(-1, -2)
        if (studio != null) {
            val sk = dev.romtweaker.app.StudioClock(ctx)
            val cfg = dev.romtweaker.app.StudioCfg.parse(studio)
            sk.applyConfig(cfg)
            sk.translationX = cfg.cx / 100f * ctx.resources.displayMetrics.widthPixels
            inflated = sk
            ml.width = -2
            ml.gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
            ml.topMargin = (maxOf(cfg.top, 42f) * d).toInt()
            ml.bottomMargin = (24 * d).toInt()
        } else {
            val pkg = ctx.createPackageContext(APP, Context.CONTEXT_INCLUDE_CODE or Context.CONTEXT_IGNORE_SECURITY)
            val id = pkg.resources.getIdentifier("preview_lockscreen_clock_$n", "layout", APP)
            if (id == 0) { Ev.warn(x, TAG, "ic: no existe el layout $n en la app"); return }
            inflated = LayoutInflater.from(pkg).inflate(id, null)
            if (n != 10) titleAll(inflated)
            if (sc != 100) scaleText(inflated, sc / 100f)
            ml.topMargin = (top * d).toInt()
            ml.bottomMargin = (bot * d).toInt()
        }
        val c: FrameLayout
        if (cur != null && cur.parent === r) {
            c = cur
            c.removeAllViews()
        } else {
            (cur?.parent as? ViewGroup)?.removeView(cur)
            c = FrameLayout(ctx)
            c.id = View.generateViewId()
            var lp: ViewGroup.LayoutParams
            try {
                val k = Class.forName("androidx.constraintlayout.widget.ConstraintLayout\$LayoutParams", false, r.javaClass.classLoader)
                lp = k.getConstructor(Int::class.javaPrimitiveType, Int::class.javaPrimitiveType).newInstance(-1, -2) as ViewGroup.LayoutParams
                for (f in listOf("topToTop", "startToStart", "endToEnd")) k.getField(f).setInt(lp, 0)
            } catch (e: Throwable) { lp = FrameLayout.LayoutParams(-1, -2) }
            c.layoutParams = lp
            r.addView(c)
        }
        dev.romtweaker.app.StudioUnclip.all(inflated)
        c.clipChildren = false
        c.clipToPadding = false
        c.addView(inflated, ml)
        cont = WeakReference(c)
        rootRef = WeakReference(r)
        contKey = key
        hideDate(r, hd)
        try { if (!anchored(r, c.id)) anchor(r, c.id) } catch (e: Throwable) { Ev.warn(x, TAG, "ic: ancla " + Log.getStackTraceString(e)) }
        Ev.info(x, TAG, "ic: reloj " + (if (studio != null) "estudio" else n.toString()) + " top=$top bottom=$bot escala=$sc")
        // profundidad: sujeto del fondo por delante del reloj
        try {
            depthRef?.get()?.let { dv -> (dv.parent as? ViewGroup)?.removeView(dv) }
            depthRef = null
            val cfg2 = if (studio != null) dev.romtweaker.app.StudioCfg.parse(studio) else null
            if (cfg2 != null && cfg2.depth == 1 && dmask.isNotEmpty()) {
                dev.romtweaker.app.StudioWall.reset()
                val mk = dev.romtweaker.app.StudioDepth.decode(dmask)
                val wb = dev.romtweaker.app.StudioWall.hi(ctx)
                if (mk != null && wb != null) {
                    val dv = dev.romtweaker.app.DepthView(ctx)
                    dv.wall = wb; dv.mask = mk
                    dv.id = View.generateViewId()
                    var lp: ViewGroup.LayoutParams
                    try {
                        val k = Class.forName("androidx.constraintlayout.widget.ConstraintLayout\$LayoutParams", false, r.javaClass.classLoader)
                        lp = k.getConstructor(Int::class.javaPrimitiveType, Int::class.javaPrimitiveType).newInstance(-1, -1) as ViewGroup.LayoutParams
                        for (f in listOf("topToTop", "bottomToBottom", "startToStart", "endToEnd")) k.getField(f).setInt(lp, 0)
                    } catch (e: Throwable) { lp = FrameLayout.LayoutParams(-1, -1) }
                    dv.layoutParams = lp
                    r.addView(dv)
                    depthRef = WeakReference(dv)
                    Ev.info(x, TAG, "ic: profundidad activa")
                } else Ev.warn(x, TAG, "ic: profundidad sin máscara o fondo")
            }
        } catch (e: Throwable) { Ev.warn(x, TAG, "ic: profundidad " + e) }
        startMirror(c)
    }

    private fun fld(lp: Any, n: String): Int = try { lp.javaClass.getField(n).getInt(lp) } catch (e: Throwable) { -2 }
    private fun setFld(lp: Any, n: String, v: Int) { try { lp.javaClass.getField(n).setInt(lp, v) } catch (e: Throwable) { Ev.swallow(e) } }

    private fun anchoredViews(r: ViewGroup): List<View> {
        val l = ArrayList<View>()
        for (name in ANCH) {
            val id = r.resources.getIdentifier(name, "id", r.context.packageName)
            if (id != 0) r.findViewById<View>(id)?.let { l.add(it) }
        }
        return l
    }

    /** ¿Las notificaciones ya cuelgan de nuestro contenedor? Así no se repite el trabajo (ni el parpadeo) en cada cambio. */
    private fun anchored(r: ViewGroup, cid: Int): Boolean {
        val vs = anchoredViews(r)
        if (vs.isEmpty()) return false
        for (v in vs) {
            val lp = v.layoutParams ?: return false
            if (fld(lp, "topToBottom") != cid) return false
        }
        return true
    }

    /** Guarda de qué colgaban las notificaciones antes de nuestro ancla, para devolverlas a su sitio al quitar el reloj. */
    private fun saveAnchors(r: ViewGroup, cid: Int) {
        try {
            for (v in anchoredViews(r)) {
                val lp = v.layoutParams ?: continue
                if (fld(lp, "topToBottom") != cid) savedTop[v.id] = intArrayOf(fld(lp, "topToTop"), fld(lp, "topToBottom"))
            }
        } catch (e: Throwable) { Ev.swallow(e) }
    }

    private fun restoreAnchors(r: ViewGroup) {
        try {
            val n = savedTop.size
            for ((id, a) in savedTop) {
                val v = r.findViewById<View>(id) ?: continue
                val lp = v.layoutParams ?: continue
                setFld(lp, "topToTop", a[0])
                setFld(lp, "topToBottom", a[1])
                v.layoutParams = lp
            }
            savedTop.clear()
            r.requestLayout()
            Ev.mod?.let { Ev.info(it, TAG, "ic: notificaciones devueltas a su sitio original ($n)") }
        } catch (e: Throwable) { Ev.swallow(e) }
    }

    private fun wallId(c: Context): Int {
        val now = android.os.SystemClock.uptimeMillis()
        if (wIdAt != 0L && now - wIdAt < 2000L) return wId
        wIdAt = now
        wId = try { android.app.WallpaperManager.getInstance(c).getWallpaperId(android.app.WallpaperManager.FLAG_LOCK) } catch (e: Throwable) { Ev.swallow(e); 0 }
        return wId
    }

    /** El bloqueo se "minimiza" mientras aparece la galería (sirve tanto si la pulsación la detecta el sistema como si la detectamos nosotros). */
    private fun minimizeKg() {
        try {
            val k = kgRef?.get() ?: return
            k.post {
                k.animate().cancel()
                k.animate().scaleX(0.80f).scaleY(0.80f).alpha(0f).setDuration(330).setInterpolator(android.view.animation.DecelerateInterpolator(1.6f)).start()
                k.postDelayed({ k.animate().cancel(); k.scaleX = 1f; k.scaleY = 1f; k.alpha = 1f }, 1100)
            }
        } catch (e: Throwable) { Ev.swallow(e) }
    }

    /** ¿El dedo está sobre una notificación? Entonces la pulsación larga es de la notificación, no de la galería. */
    private fun overNotification(v: ViewGroup, ev: android.view.MotionEvent): Boolean {
        try {
            val id = v.resources.getIdentifier("notification_stack_scroller", "id", v.context.packageName)
            if (id == 0) return false
            val s = v.findViewById<View>(id) as? ViewGroup ?: return false
            if (!s.isShown) return false
            val loc = IntArray(2)
            val rx = ev.rawX.toInt()
            val ry = ev.rawY.toInt()
            for (i in 0 until s.childCount) {
                val c = s.getChildAt(i)
                if (c.visibility != View.VISIBLE || c.width <= 0 || c.height <= 0) continue
                c.getLocationOnScreen(loc)
                if (rx >= loc[0] && rx <= loc[0] + c.width && ry >= loc[1] && ry <= loc[1] + c.height) return true
            }
        } catch (e: Throwable) { Ev.swallow(e) }
        return false
    }

    /** Instantánea de la estructura del bloqueo (para el informe de diagnóstico). */
    fun snap(why: String, force: Boolean) {
        try {
            val v = lastView?.get()
            val r = if (v != null) root(v) else null
            if (r == null) { Snap.note("todavía no hay una pantalla de bloqueo conocida (" + why + ")"); return }
            Snap.write(r, why, debugState(), force)
        } catch (e: Throwable) { Ev.swallow(e) }
    }

    fun debugState(): String {
        val c = cont?.get()
        return "estudio=" + (if (c == null) "no" else "sí w=" + c.width + " h=" + c.height + " hijos=" + c.childCount + " alpha=" + c.alpha + " ty=" + c.translationY + " adjunto=" + c.isAttachedToWindow) +
            " · relojes de serie=" + stock.size + " · espejo=" + mirroring + " · construyendo=" + building + " · profundidad=" + (depthRef?.get() != null) +
            " · errores=" + errs + " · anclas guardadas=" + savedTop.size + " · pulsación del sistema=" + lpHooked
    }

    /** Pone las notificaciones (y los iconos de AOD) justo debajo del contenedor del reloj. */
    private fun anchor(r: ViewGroup, cid: Int) {
        saveAnchors(r, cid)
        val k = Class.forName("androidx.constraintlayout.widget.ConstraintSet", false, r.javaClass.classLoader)
        val cs = k.getConstructor().newInstance()
        for (i in 0 until r.childCount) { val ch = r.getChildAt(i); if (ch.id == View.NO_ID) ch.id = View.generateViewId() }
        val I = Int::class.javaPrimitiveType
        k.methods.first { it.name == "clone" && it.parameterTypes.size == 1 && it.parameterTypes[0].isAssignableFrom(r.javaClass) }.invoke(cs, r)
        val conn = k.getMethod("connect", I, I, I, I)
        val clear = k.getMethod("clear", I, I)
        conn.invoke(cs, cid, 6, 0, 6)
        conn.invoke(cs, cid, 7, 0, 7)
        conn.invoke(cs, cid, 3, 0, 3)
        for (name in listOf("nssl_placeholder", "aod_notification_icon_container")) {
            val nid = r.resources.getIdentifier(name, "id", r.context.packageName)
            if (nid != 0) { clear.invoke(cs, nid, 3); conn.invoke(cs, nid, 3, cid, 4) }
        }
        k.methods.first { it.name == "applyTo" && it.parameterTypes.size == 1 && it.parameterTypes[0].isAssignableFrom(r.javaClass) }.invoke(cs, r)
    }
}
