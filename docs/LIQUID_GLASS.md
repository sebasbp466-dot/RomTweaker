# Liquid glass / cristal v2 — notas y plan

## Referencia: Kyant0/AndroidLiquidGlass (librería "Backdrop")
Compose Multiplatform, `io.github.kyant0:backdrop`, licencia Apache-2.0 (© 2025 Kyant). Es compatible con GPL-3.0 si se conserva el aviso de copyright/licencia (archivo NOTICE y pantalla de créditos) y se indican los cambios. Los efectos con shader (AGSL `RuntimeShader`) exigen Android 13 (API 33) o más.
Archivos clave: `backdrop/src/commonMain/kotlin/com/kyant/backdrop/internal/Shaders.kt` (AGSL), `effects/Lens.kt`, `effects/Blur.kt`, `effects/ColorFilter.kt`, `highlight/*`.

## Técnica (AGSL)
- SDF de rectángulo redondeado `sd`. Si `-sd >= refractionHeight` el píxel no se toca; si no: `d = circleMap(1 - (-sd)/refractionHeight) * refractionAmount` con `circleMap(x) = 1 - sqrt(1 - x²)`; `grad = normalize(gradSdRoundedRect(...) + depthEffect*normalize(centeredCoord))`; se muestrea el fondo en `coord + d*grad` (con `refractionAmount` negativo).
- Dispersión cromática: 7 muestras (rojo→violeta) desplazadas por `chromaticAberration * (x*y)/(halfW*halfH)` con pesos RGB.
- Resalte de borde: `intensity = pow(|dot(grad, (cos a, sin a))|, falloff)` multiplicado por el color; versión ambiental con `step`.
- Cadena de efectos de la librería: copia del fondo → blur → vibrancy/color → lens (refracción) → highlight → sombras.

## Plan para RomTweaker
1. App (Views): capa de vidrio reutilizable con `RenderEffect` (blur) + `RuntimeShader` (refracción + resalte) sobre el fondo de pantalla ya detectado; tarjetas, botones, tab bar, sliders y hojas inferiores con vidrio; el resalte sigue al dedo.
2. Reloj "Cristal v2": máscara del texto → blur → campo de alturas → normales → refracción del fondo + especular + sombra interior + borde claro; parámetros de grosor, refracción, dispersión y brillo; se mantienen Sólido/Mezcla/Cristal/Superpos. y "Solo contorno".
3. Rendimiento: blur y shader a media resolución, sin redibujar en reposo; aviso "solo dispositivos potentes"; sin AGSL (<API 33) caer a translúcido + blur simple.
4. Atribución a Kyant0 (Apache-2.0) y a Glass Layer en créditos/NOTICE.
