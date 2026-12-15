# RomTweaker — guía para Claude (léela entera; el detalle está en docs/)

> Chat nuevo: lee este archivo y `docs/ESTADO.md`. El usuario solo dirá "Sigue RomTweaker".

App Android con root + módulo libxposed (API 102) para personalizar ROMs: reloj de pantalla de bloqueo (galería + editor), iconos, blur, AOD y más. Paquete `dev.romtweaker.app`. Kotlin con Views programáticas (sin layouts XML ni Compose). Licencia GPL-3.0. Hecha por vibe coding con Claude; el dueño decide.

## Cómo trabaja el usuario (OBLIGATORIO)
- Habla español. Plan GRATIS de Claude: el límite de 5 h le corta las respuestas. "Dilo otra vez" = se cortó: manda LO IMPORTANTE primero (archivo con SendUserFile + comando con SendUserMessage), mensajes cortos.
- Solo usa Termux en su teléfono: SIEMPRE UN SOLO comando que lo haga todo. Forma estándar, en el MISMO mensaje que el script: `cd ~ && cp /sdcard/Download/<script>.sh . ; bash <script>.sh`
- Diagnósticos 100 % por código: sin capturas, sin bloquear/desbloquear a mano, sin pasos manuales.
- Cero datos personales o tokens en el repo (AppInfo.REPO = solo owner/repo). No descargar fotos de personas públicas.
- Commits terminan con: `Co-Authored-By: Claude Sonnet 5.5 <noreply@anthropic.com>` y `Claude-Session: <url de la sesión>`. Los commits solo de documentación llevan `[skip ci]`.
- Cuidar el límite: respuestas cortas, trabajo en lotes (varias herramientas a la vez), videos/imágenes se analizan UNA vez con subagentes y se guardan como texto en docs/, nada de logs largos en el chat. Al cerrar cada fase: actualizar "Estado" aquí y docs/ESTADO.md y sugerir chat nuevo.

## Flujo de entrega
1. Claude parchea el código en su sandbox, comprueba que compila (kotlinc contra android.jar + libxposed) y prueba el script en un Termux falso (stubs de gh/su/cmd/settings).
2. Entrega UN script `rt_<tema>.sh` + su comando. El script (en `~/RomTweaker`): `git pull --rebase`, parchea, commit + push; GitHub Actions (`.github/workflows/build.yml`) compila (~10 min) y publica el release `v<N>`; el script espera con `gh run`, baja el APK, lo instala con root (`pm install -r -d`) y abre la app. Si la compilación falla muestra el error y hace `git revert`.
3. Cada script lleva al inicio los helpers `rt_poll rt_sha rt_err rt_install` (ver docs/ESTADO.md; si hace falta, copiarlos de un script previo).
4. Diagnósticos: script que deja `/sdcard/Download/rt_<tema>.txt` para que el usuario lo adjunte.

## Mapa del código (`app/src/main/java/dev/romtweaker/app/`)
- Hub y UI: `HubActivity` (pestañas Inicio/Iconify/Sistema/Bloqueo/Más), `MainActivity`, `ClassicHost`/`ClassicPages`, `IconifyHub`, `SysPage` (pestaña Sistema: Blur, AOD, fondo), `Ui`, `RtUi`, `M3`, `Glass` (`LiquidGlassDrawable`), `Tweaks`/`Actions`/`Extras`, `ControlCenter`.
- Reloj de bloqueo: `LockGalleryActivity` (galería estilo HyperOS), `ClockEditActivity` (editor; el tirador de la esquina inferior derecha cambia ancho/alto), `ClockFace`/`ClockMetrics`, `StudioCore`/`StudioCustom`/`StudioAI` (estudio + IA Gemini), `IcClocks` (60 relojes Iconify), `LockStudio`/`LockXp`/`LockPanelService`/`LockActivity`.
- Sistema/root: `Root`/`Rx`, `Lsp`, `RomInfo`, `SysScan`, `Health*` (diagnóstico), `RtLog`/`CrashLog`/`RtShare`.
- Módulo libxposed en `xp/`: `ModuleMain` (corre en com.android.systemui), `IcModule`, `IcxHide`/`IcxScan`, `Ev`, `XpBridge`.
- Protocolo app↔módulo: remote prefs grupo `rt` (claves `lk_*`, `sc_on`, `sc_cfg`, `ic_on`, `depth_mask`, `sticker`) + broadcast `dev.romtweaker.app.MODULE_EVENT`.
- Vector entrega varios `onPackageReady` por proceso de SystemUI con class loaders distintos: el módulo instala sobre el loader que ve las clases de SystemUI (sonda `Class.forName`), sin filtro `isFirstPackage`, y salta el proceso `:screenshot`.

## Estado (2026-12-14) y hoja de ruta
Funciona: 60 relojes Iconify + estilos propios, editor, galería, Blur, pestaña Sistema, módulo corregido. Falla: AOD (la opción aparece y no hace nada; causa y plan en docs/ESTADO.md §AOD).
Pedido del usuario (cada paso = un comando):
1. AOD real + fondo de pantalla en el AOD, reversible.
2. REDISEÑO VISUAL TOTAL: minimalista tipo Apple, animaciones fluidas con muelles, cristal/liquid glass v2 (docs/LIQUID_GLASS.md), galería nueva, tirador del reloj mejor.
3. Copiar animaciones y transiciones de HyperOS 4: launcher, isla, sombra de notificaciones/centro de control (docs/HYPEROS4.md, en preparación).
4. Notificaciones apiladas, Recientes tipo iPhone, bienvenida estilo Apple con idiomas, bot de Telegram para reportes, release pública con créditos (Iconify, Glass Layer, Kyant0).
Existe un paquete B1 (I18n, MlTranslate, Perms, WelcomeActivity, assets/i18n) hecho antes y NO integrado: si no aparece en el repo, rehacerlo.
