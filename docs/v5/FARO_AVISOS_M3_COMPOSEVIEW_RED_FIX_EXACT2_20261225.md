# Avisos M3 RED_FIX exact2 test/workflow
Base 2a5a07f88985fb933c2dbae006b53b866ccfa065, guardia 51823184701 SUCCESS, writer RELEASED 5026. Fuente 43bba8b7fb1932ba77f4905e1f91d3afc2782c94, guardia 51822773554 SUCCESS; CI 51822773952 red.
## B7 RED_FIX
Job 160213343171 falla compileProductFirstDevAndroidTestKotlin: import androidx.activity.compose.setContent no disponible en classpath androidTest, S4AvisosM3ProductAndroidTest.kt:7; APK productor no emitido, 6 Android NOT_RUN, cero PASS. Original ZIP 17863586635 SHA256 a9f02e85a9915b68a06a101fe2fcb2165ebea61819831412f27fba877b4bb8db CRC PASS, source exacto; apk-attempt-1.log SHA256 5f1df89580c8973b99f55366094d2fe07a55cd0118e8b89bca1ad0aaa2851f8a. No error reportado de Kotlin productivo. Guardias OK. No retry del mismo SHA para fallo de compilación. No tocar build.gradle ni agregar dependencia.
## B1
Única falla causal del target M3 en import de extensión, no de lógica visual. Mantener autoridad cero y todas las pruebas Android previstas.
## B2
Montar preview únicamente en instrumentación con android.widget.FrameLayout / ComposeView (Compose UI ya expuesto al test), setContentView público de Activity y ComposeView.setContent, preservar safeDrawingPadding y activity lifecycle. No tocar el launcher ni otros hosts. No cambiar oráculos, labels, prioridad ni capturas.
## B3
Ruta ComposeView pública ya usada por integración Compose/View Android; documentación oficial https://developer.android.com/develop/ui/compose/migrate/interoperability-apis/compose-in-views. Evitar dependencia activity-compose en classpath de test; no agregar infraestructura.
## B4 exact2
- v5/app/src/productFirstG0AndroidTest/kotlin/ar/com/faro/v5/app/S4AvisosM3ProductAndroidTest.kt
- .github/workflows/faro-v5-product-first-avisos-m3-android.yml
Subset exact4 autorizado Sentinel_6ce987472e10819187ffe2b9bd90a5ea; no ampliación. READY separado tras guard.
## B5
Conservar seis Android y 20 PNG planificados; restaurar scope verifier a exact2 RED_FIX y baseline fuente roja, verificar identidad y diff; compilar de nuevo por nueva SHA. Si dos fallos misma causa STOP diagnóstico. No tocar otros workflows históricos por este resultado.
