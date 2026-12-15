# Estado técnico (2026-12-14)

## Dispositivo de pruebas
Redmi 9 (lancelot), LineageOS 24.0 nightly 2026-12-05 (Android 17, SDK 37), kernel 4.19, 1080x2340 LCD, SELinux Enforcing, `ro.debuggable=0`, bloqueo seguro con huella. Root: KernelSU 3.4.2 + Vector v2.2 (zygisk_vector) + Zygisk Next 1.5.3. Termux con `gh`.

## Toolchain del sandbox de Claude (se pierde entre sesiones; recrearla si hace falta)
- Comprobación rápida: `kotlinc` 2.x contra `android.jar` (API 34+) + `lx.jar` (libxposed API 102 compilado de sus fuentes) + stubs de ML Kit. Si solo imprime "exit: done", compila. La compilación real la hace GitHub Actions.
- Termux falso para probar scripts: HOME temporal con repo git + remoto bare y, en el PATH, stubs de gh, pkg, su, cmd, settings, getprop, dumpsys, input, killall, pidof, screencap y logcat (escenarios feliz / ciego / falla).
- Análisis de videos barato: ffmpeg a 30 fps → hojas de contacto 6x2 (12 cuadros con la hora) → subagentes leen las hojas en un solo lote y escriben el resultado como texto. Nunca ver el mismo video dos veces.

## Blur — funciona (confirmado)
`settings put global disable_window_blurs 0|1` + `setprop persist.sysui.disableBlur 0|1`.

## Overlays FRRO (`cmd overlay fabricate`)
- `cmd overlay fabricate --target <pkg> --name <n> <pkg>:<tipo>/<nombre> <tipo> <valor>`; el id sale como `com.android.shell:<n>` en `cmd overlay list --user 0`; activar con `cmd overlay enable --user 0 <id>`.
- Bool: `0x12 0xffffffff` (true) / `0x12 0` (false). La palabra `boolean` NO funciona. String: `string '<valor>'`.
- NO sobreviven al reinicio. Falta reaplicarlos al arrancar (módulo KSU con `service.sh`; `SysCfg.persistProp` ya crea `/data/adb/modules/romtweaker_props` para system.prop).
- SystemUI y Settings ven el overlay en vivo; system_server NO (ver AOD).

## AOD (pantalla siempre activa) — sin resolver
Síntoma: en Ajustes aparece "Pantalla siempre activa" con un solo interruptor y al activarlo no pasa nada.
Hechos (LineageOS 24, sin overlays): `config_dozeAlwaysOnDisplayAvailable=false`, `config_dozeComponent` vacío, `config_dozeAlwaysOnEnabled=true`, `config_dozeAfterScreenOffByDefault=true`, `config_screenBrightnessDoze=1`, `config_screenBrightnessDozeFloat=0.0`, `config_displayBlanksAfterDoze=true`, `config_dozeSupportsAodWallpaper=false`, `config_dozeSupportsAodInactivityDetection=false`. SystemUI: `doze_display_state_supported=false` y `doze_suspend_display_state_supported=false` (DOZE→ON, válido en LCD). Android 17 ya trae el soporte nativo de "fondo en el AOD" (clase `DozeWallpaperState`, `Settings.Secure.doze_always_on_wallpaper_enabled`, textos en Settings) pero desactivado por `config_dozeSupportsAodWallpaper=false`; por eso Ajustes solo muestra un interruptor.
Prueba decisiva (rt_aod2): con FRRO `config_dozeAlwaysOnDisplayAvailable=true` (bool) y `config_dozeComponent=com.android.systemui/com.android.systemui.doze.DozeService` (string) + `settings put secure doze_always_on 1`, SystemUI dice `getAlwaysOn(): true` pero `dumpsys dreams` (system_server) sigue con `getDozeComponent()=null`. El overlay en vivo no llega a system_server; por eso no hay AOD.
Por probar, en este orden: (a) refrescar system_server en vivo: `am update-appinfo --user 0 android`, alternar `doze_always_on`/`doze_enabled`, desactivar+activar el overlay, mirar `dumpsys package android | grep overlayPaths` y `dumpsys overlay`; (b) RRO estático (`android:targetPackage="android" android:isStatic="true"`) entregado por un módulo KSU en `system/product/overlay/*.apk` (pide reinicio; compilar con aapt2 en Actions; ojo con el overlayable-policy de `config_doze*`); (c) hook de `AmbientDisplayConfiguration` en system_server desde el módulo (añadir scope `system` en Vector; un reinicio). Después: reaplicar al arrancar y activar el fondo en el AOD (`config_dozeSupportsAodWallpaper` + `settings put secure doze_always_on_wallpaper_enabled 1`).
Pruebas de suspensión por código: `input keyevent 223` (dormir), `224` (despertar), `26` (power); CPU despierta con `/sys/power/wake_lock`; `screencap -p`; `logcat -b all -d -T "MM-DD HH:MM:SS.000"`.

## Fondo de pantalla (detección automática)
Legibles con root en `/data/system/users/0/`: `wallpaper`, `wallpaper_orig`, `wallpaper_info.xml` y `wallpaper_lock` (si el bloqueo tiene otro). `StudioCore.refreshIfChanged` recarga cuando cambian.

## Scripts entregados (historial corto)
rt_fix1 (módulo: class loader correcto) · rt_sys1 (pestaña Sistema: Blur/AOD/fondo) · rt_aod1 (diagnóstico AOD de solo lectura) · rt_aod2 (prueba en vivo del AOD) · rt_docs1 (estos documentos).

## Lecciones
- Verificar por código en el teléfono antes de prometer un efecto (el FRRO "funciona" en Ajustes y aun así system_server no lo ve).
- Un diagnóstico tomado tras reiniciar no refleja estados vivos (los FRRO desaparecen).
- Vector: varios `onPackageReady` por proceso; elegir el class loader que ve las clases de SystemUI.
