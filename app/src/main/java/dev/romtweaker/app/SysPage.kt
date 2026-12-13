package dev.romtweaker.app

import android.app.Activity
import android.content.Context
import android.graphics.Outline
import android.view.View
import android.view.ViewOutlineProvider
import android.widget.ImageView
import android.widget.LinearLayout

/** Ajustes de sistema que muchas ROMs no muestran: blur de ventanas y pantalla siempre activa (AOD). Todo con root, verificado y reversible. */
object SysCfg {
    const val N_AVAIL = "rt_aod_avail"
    const val N_COMP = "rt_aod_comp"
    const val DOZE_COMPONENT = "com.android.systemui/com.android.systemui.doze.DozeService"
    private val rAvail = Res("android", "bool", "config_dozeAlwaysOnDisplayAvailable")
    private val rComp = Res("android", "string", "config_dozeComponent")

    class Blur(val on: Boolean, val supported: Boolean)
    class Aod(val available: Boolean, val on: Boolean)
    class Wall(val file: String, val size: Long, val mtime: Long)

    private fun sget(ns: String, k: String): String {
        val v = Root.su("settings get $ns $k").second.trim()
        return if (v == "null" || v.contains("Exception") || v.contains("Error")) "" else v
    }

    private fun persistProp(k: String, v: String): Boolean {
        val dir = "/data/adb/modules/romtweaker_props"
        val m = Root.su(
            "mkdir -p " + dir + " && ([ -f " + dir + "/module.prop ] || printf 'id=romtweaker_props\\nname=RomTweaker props\\nversion=1\\nversionCode=1\\nauthor=RomTweaker\\ndescription=Propiedades de RomTweaker\\n' > " + dir + "/module.prop)" +
                " && (grep -v " + Root.q("^" + k + "=") + " " + dir + "/system.prop > " + dir + "/system.prop.tmp 2>/dev/null; true)" +
                " && echo " + Root.q(k + "=" + v) + " >> " + dir + "/system.prop.tmp && mv " + dir + "/system.prop.tmp " + dir + "/system.prop"
        )
        return m.first == 0
    }

    fun blur(): Blur {
        val sup = Root.prop("ro.surface_flinger.supports_background_blur").trim()
        val off = sget("global", "disable_window_blurs") == "1" || Root.prop("persist.sysui.disableBlur").trim() == "true"
        return Blur(!off, sup == "1" || sup == "true")
    }

    fun setBlur(on: Boolean): String {
        val sb = StringBuilder()
        Root.su("settings put global disable_window_blurs " + (if (on) "0" else "1"))
        Root.su("setprop persist.sysui.disableBlur " + (if (on) "false" else "true"))
        val sup = Root.prop("ro.surface_flinger.supports_background_blur").trim()
        var reboot = false
        if (on && sup != "1" && sup != "true") {
            reboot = persistProp("ro.surface_flinger.supports_background_blur", "1")
        }
        val ok = blur().on == on
        sb.append(if (ok) (if (on) "✓ Blur activado" else "✓ Blur desactivado (como venía en tu ROM)") else "✗ No pude cambiar el blur")
        if (reboot) sb.append("\nTu ROM no declara el soporte al arrancar: lo dejé guardado, reinicia el teléfono para que surta efecto.")
        RtLog.i("sistema", sb.toString().replace('\n', ' '))
        return sb.toString()
    }

    private fun fabCmd(r: Res, name: String, type: String, data: String): String =
        "cmd overlay fabricate --target " + r.target + " --name " + name + " " + r.target + ":" + r.type + "/" + r.name + " " + type + " " + Root.q(data) +
            " && cmd overlay enable --user 0 \$(cmd overlay list --user 0 | grep -o '[A-Za-z0-9_.]*:" + name + "' | head -n 1)"

    private fun effective(r: Res, want: String): Boolean {
        val v = TweakOps.lookup(r).trim().lowercase()
        return if (want == "true") v.contains("true") && !v.contains("false") else v.contains(want.lowercase())
    }

    private fun fab(ctx: Context, r: Res, name: String, variants: List<Pair<String, String>>, want: String): String {
        val steps = variants.map { Adapt.Step(it.first + " " + it.second, fabCmd(r, name, it.first, it.second)) }
        return Adapt.attempt(ctx, "aod-" + name, steps) { try { Thread.sleep(350) } catch (e: Throwable) { RtLog.swallow(e) }; effective(r, want) }
    }

    private fun disableOverlay(name: String): Int {
        var n = 0
        for (l in Adapt.listOverlays().lines()) {
            val x = l.trim()
            if (x.startsWith("[x]")) {
                val id = x.substring(3).trim()
                if (id.endsWith(":" + name)) { Root.su("cmd overlay disable --user 0 " + Root.q(id)); n++ }
            }
        }
        return n
    }

    fun aod(): Aod {
        val av = effective(rAvail, "true")
        return Aod(av, av && sget("secure", "doze_always_on") == "1")
    }

    fun setAod(ctx: Context, on: Boolean): String {
        val sb = StringBuilder()
        if (on) {
            val a = fab(ctx, rAvail, N_AVAIL, listOf("boolean" to "true", "0x12" to "0xffffffff", "0x12" to "1"), "true")
            val c = fab(ctx, rComp, N_COMP, listOf("string" to DOZE_COMPONENT, "0x03" to DOZE_COMPONENT), DOZE_COMPONENT)
            val good = a.startsWith("✓") && c.startsWith("✓")
            if (good) {
                Root.su("settings put secure doze_always_on 1")
                Root.su("settings put secure doze_enabled 1")
                Root.su("killall com.android.systemui")
                sb.append("✓ AOD activado. Apaga la pantalla para verlo; también aparece en Ajustes → Pantalla.")
            } else {
                sb.append("✗ No pude activar el AOD en esta ROM.\n").append(a.lines().take(3).joinToString("\n")).append('\n').append(c.lines().take(3).joinToString("\n"))
            }
        } else {
            disableOverlay(N_AVAIL); disableOverlay(N_COMP)
            Root.su("settings put secure doze_always_on 0")
            Root.su("killall com.android.systemui")
            sb.append("✓ AOD desactivado (la opción vuelve a como estaba en tu ROM).")
        }
        RtLog.i("sistema", sb.toString().replace('\n', ' '))
        return sb.toString()
    }

    fun wallInfo(): Wall? {
        val r = Root.su("for f in wallpaper_lock wallpaper; do p=/data/system/users/0/\$f; if [ -f \$p ]; then echo \"\$f \$(stat -c '%s %Y' \$p)\"; break; fi; done").second.trim()
        val t = r.split(" ")
        if (t.size < 3) return null
        return Wall(t[0], t[1].toLongOrNull() ?: 0L, (t[2].toLongOrNull() ?: 0L) * 1000L)
    }
}

object SysPage {
    @Volatile private var lastCheck = 0L
    @Volatile private var lastSig = ""
    @Volatile private var cBlur: SysCfg.Blur? = null
    @Volatile private var cAod: SysCfg.Aod? = null
    @Volatile private var cWall: SysCfg.Wall? = null

    private fun kb(n: Long): String = if (n >= 1048576L) String.format("%.1f MB", n / 1048576.0) else (n / 1024L).toString() + " KB"

    fun addCards(act: Activity, m: M3, p: LinearLayout, say: (String) -> Unit, refresh: () -> Unit) {
        val now = System.currentTimeMillis()
        if (now - lastCheck > 4000L) {
            lastCheck = now
            Thread {
                try {
                    StudioWall.refreshIfChanged(act)
                    val b = SysCfg.blur()
                    val a = SysCfg.aod()
                    val w = SysCfg.wallInfo()
                    if (StudioWall.cached() == null) StudioWall.get(act)
                    val sig = "" + b.on + b.supported + a.available + a.on + (w?.file ?: "") + (w?.mtime ?: 0L) + (StudioWall.cached() != null)
                    cBlur = b; cAod = a; cWall = w
                    if (sig != lastSig) { lastSig = sig; act.runOnUiThread { refresh() } }
                } catch (e: Throwable) { RtLog.swallow(e) }
            }.start()
        }
        val done = { r: String -> lastCheck = 0L; act.runOnUiThread { say(r); refresh() } }

        // ---- Blur ----
        val cb = m.card()
        cb.addView(m.tv("Blur del sistema", 18f, m.onSurface, true), m.lp(m.MP, m.WC, 0, 0, 0, 4))
        cb.addView(m.tv("Desenfoque de fondo en el panel de notificaciones, ajustes rápidos, Recientes y diálogos. Al desactivarlo vuelve a como lo traía tu ROM.", 13f, m.onSurfaceVar), m.lp(m.MP, m.WC, 0, 0, 0, 6))
        val bs = cBlur
        val bsub = if (bs == null) "Comprobando…" else if (bs.on && bs.supported) "Activo" else if (bs.on) "Activado (tu ROM no declara el soporte: reinicia si no se ve)" else "Desactivado"
        cb.addView(m.switchRow("Blur de ventanas", bsub, bs?.on ?: false) { v ->
            say(if (v) "Activando blur…" else "Desactivando blur…")
            Thread { done(SysCfg.setBlur(v)) }.start()
        })
        p.addView(cb, m.lp(m.MP, m.WC, 0, 0, 0, 12))

        // ---- AOD ----
        val ca = m.card()
        ca.addView(m.tv("Pantalla siempre activa (AOD)", 18f, m.onSurface, true), m.lp(m.MP, m.WC, 0, 0, 0, 4))
        ca.addView(m.tv("Muestra reloj y avisos con la pantalla apagada. Tu ROM no trae la opción: aquí se activa y aparece también en Ajustes. En pantallas LCD gasta más batería que en AMOLED. Al desactivarlo desaparece de nuevo.", 13f, m.onSurfaceVar), m.lp(m.MP, m.WC, 0, 0, 0, 6))
        val ao = cAod
        val asub = if (ao == null) "Comprobando…" else if (ao.on) "Activa" else if (ao.available) "Disponible, desactivada" else "La ROM no la ofrece (se activará al encender)"
        ca.addView(m.switchRow("Mostrar AOD", asub, ao?.on ?: false) { v ->
            say(if (v) "Activando AOD (reinicia SystemUI)…" else "Desactivando AOD…")
            Thread { done(SysCfg.setAod(act, v)) }.start()
        })
        p.addView(ca, m.lp(m.MP, m.WC, 0, 0, 0, 12))

        // ---- Fondo de pantalla ----
        val cw = m.card()
        cw.addView(m.tv("Tu fondo de pantalla", 18f, m.onSurface, true), m.lp(m.MP, m.WC, 0, 0, 0, 4))
        val bmp = StudioWall.cached()
        val w = cWall
        if (bmp != null) {
            val iv = ImageView(act)
            iv.setImageBitmap(bmp)
            iv.scaleType = ImageView.ScaleType.CENTER_CROP
            iv.clipToOutline = true
            val rad = m.dp(18).toFloat()
            iv.outlineProvider = object : ViewOutlineProvider() {
                override fun getOutline(view: View, outline: Outline) { outline.setRoundRect(0, 0, view.width, view.height, rad) }
            }
            cw.addView(iv, m.lp(m.MP, m.dp(190), 0, 6, 0, 8))
        }
        val winfo = if (w != null) "Detectado solo, sin tocar nada: " + w.file + " · " + kb(w.size) + " · " + android.text.format.DateFormat.format("d MMM HH:mm", w.mtime)
        else "No pude leer el archivo del fondo (¿root concedido?). Se usará el fondo que elijas en el editor."
        cw.addView(m.tv(winfo, 13f, m.onSurfaceVar), m.lp(m.MP, m.WC, 0, 0, 0, 8))
        cw.addView(m.tonal("Detectar de nuevo") { StudioWall.reset(); lastCheck = 0L; lastSig = ""; say("Leyendo el fondo…"); refresh() })
        p.addView(cw, m.lp(m.MP, m.WC, 0, 0, 0, 12))
    }
}
