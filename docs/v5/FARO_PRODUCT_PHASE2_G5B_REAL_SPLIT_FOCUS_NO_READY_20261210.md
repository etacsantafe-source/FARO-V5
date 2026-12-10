# Producto Primero · G5B · foco real y revocación DEV

Unidad propuesta `S4_PRODUCT_FIRST_F2_G5B_REAL_SPLIT_FOCUS_DEV`. **NO READY; sin código, CI ni PASS del paquete.** Esta prueba no declara P0 o G5 global cerrado. La aceptación física G6 queda fuera.

Fuente de registro `52dc5880b26e111d008ce243f55c5bce6ee8d470`; se publica junto a B7 P0-04D4 sin otorgar autorización funcional.

## B1 — Diferencial y evidencia
P0H-T03 y P0F-R04 requieren una pérdida real de foco en pantalla dividida. [P0-02B](FARO_PRODUCT_PHASE2_P002B_OBJECTIVE_RADAR_B7_20261209.md) y [P0-03A](FARO_PRODUCT_PHASE2_P003A_FINANCE_ANNUAL_READ_B7_20261209.md) cubren reanudaciones y callbacks, no el sistema en pantalla dividida real. [P0-03B](FARO_PRODUCT_PHASE2_P003B_FINANCE_CALENDAR_B7_20261209.md) conserva ventanas y redacción en cambio de sesión. [G5A](FARO_PRODUCT_PHASE2_G5A_OFFLINE_JOURNEY_B7_20261210.md) une Chat, Inicio, Finanzas y el presupuesto offline, no verifica dos Activity simultáneas. Código vigente de `FaroV5ProductFirstDevActivity`: la pérdida de focus o top-resumed llama a revoke en los lectores separados. Las dos superficies también exigen gesto explícito y origen sellado. Cliente, asesores y stores no se modifican.

## B2 — Comparación y reutilización
Conservar la continuidad visual de V4.4 sin heredar identidad, datos, permisos ni acciones al recuperar foco (auditoría Producto Primero). Reusar la estrategia ya probada por `scripts/v5/test_w11_a4_exact_artifact_split_focus.py` para iniciar la segunda ventana y observar tareas, no su launcher, credenciales, código ni evidencia para ProductFirst. Corregir el criterio heredado de salida: no basta dejar de ver dos tiles; exigir la línea visible en fullscreen del mismo task de ProductFirst y su foco real. La lectura positiva antes/después es sólo para verificar revocación; no se repite la campaña G5A.

## B3 — Alternativas
- **ADAPTAR** [Activity / onTopResumedActivityChanged](https://developer.android.com/reference/android/app/Activity#onTopResumedActivityChanged(boolean)): hay múltiples Activity RESUMED en multi-window; usar pruebas desde fuera del proceso con API35, dump de WindowManager/ActivityTaskManager (task ID, modo, visibilidad, foco y PID) y [UI Automator del SDK](https://developer.android.com/training/testing/other-components/ui-automator) para UI de dos apps. Reusar herramientas y CI actuales; no añadir dependencias a APK, servicios ni permisos del usuario. Mantener tolerancia acotada por versión/latencia; sólo se afirma lo que el AVD demuestre.
- **DESCARTAR** `wm size`, recreación sola, inyección de callbacks o tocar UI por coordenadas sin verificar paquete, ventana y gesto: pueden tener el mismo layout pero no dos tareas realmente visibles y no prueban el riesgo multi-resume. **REFERENCIA** ensayo físico: útil más adelante, reservado a Diego y no equiparable a esta ejecución.

## B4 — Contrato y rutas exactas (2)
1. `scripts/v5/test_product_first_g5b_real_split_focus.py`
2. `.github/workflows/faro-v5-product-first-g5b-real-split-focus-android.yml`

Dos casos, inicio/Radar de Objetivos y lectura Finanzas, ProductFirst DEV normal y cuatro estados precisos: sin datos, toque legítimo con señal/saldo, foco en Ajustes mientras siguen las dos tareas visibles y FARO mantiene PID, retorno sin señal/saldo hasta otro toque. En Finanzas verificar la cuenta/moneda elegida (no sumar ARS/USD) y en Radar cobertura parcial, sin habilitar fuente nueva. Regreso a fullscreen verificado, no basta revisar que el split desapareció. Fixture sellado y APK del SHA exacto, emulador API35 real, 200 %, sin INTERNET ni datos reales. Capturar observaciones originales, XML/JUnit sin errores/skip para los casos reclamados y hash de APK; no cambiar código del app, assets certificados ni autoridad.

## B5 — Negativos y STOP
Si el AVD no ofrece multi-window o no permite demostrar PID, IDs de task, ambos visibles, ventana superior Ajena y retorno real, registrar NOT_RUN/FAIL según caso; no sustituir por resizing o callbacks. Un solo SHA e instalación durante cada caso. Medir/redactar datos cuando FARO aún visible sin foco si accesible, y siempre antes de una consulta nueva: vuelven sólo con gesto fresco. Sin Review creada, Apply, recibos, stock, pagos ni writes de negocio; verificar ausencia de raíces mutables y digest estable de los fixtures. Cualquier pérdida de aislamiento es RED y requiere permiso funcional propio. Sin repetir W11, sin G15 físico, sin main/V4.4, sin producción ni Auto/Noche. Las brechas de Radar/Asuntos y flujos no certificados siguen pendientes; el PASS de G5B no equivale a P0 GLOBAL PASS.

### Límites de la aceptación global
La integración ProductFirst sólo monta Radar de Objetivos en Inicio. No atribuirle el cap/deduplicación con más de cuatro señales o el handoff de Asuntos a Chat usando evidencia W09 de otro host. Las vistas actuales de Finanzas separan cuentas y ventanas; este paquete no acredita gestión general de obligaciones ni ingresos fuera de los fixtures existentes. Registrar esos casos como pendientes de alcance o NOT_RUN, no como fallos de G5B ni como PASS global.
