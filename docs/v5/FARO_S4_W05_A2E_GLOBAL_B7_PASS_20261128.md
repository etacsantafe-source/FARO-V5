# FARO V5 — W05-A2E · B7 PASS global inventario DEV

Fecha: 2026-11-28 (Argentina). Unidad `S4_W05_A2E_GLOBAL_INVENTORY_DEV_ACCEPTANCE`. Rama `work/s3-night-20261102`.

## B7 — PASS de aceptación global en desarrollo aislado

- **Código revisado:** `6b4fcbadf179b04a7d9b97ca5f84dfed11950eb3`; B6 acotado a cuatro rutas. No se reabrieron A2A–A2D ni otras unidades certificadas.
- **B1–B5 DELTA:** `FARO_S4_W05_A2E_GLOBAL_PLAN_VERIFIER_DELTA_B1_B5_20261128.md` (blob `1aa4f23bf33b31a517d7d9eec4dbb6baa419c495`); **RED_FIX6 B7 previo:** `FARO_S4_W05_A2E_GLOBAL_B7_RED_FIX6_TRUSTED_PLAN_VERIFIER_20261128.md` (blob `adbfd30d9f0ade1b383e6ce220b1d85c8d2bb828`). Permiso exact4 independiente `2ac8d6f5a63bdf54a2b458175b17d2d94b383e5e`; guardia documental `46190075080` SUCCESS.
- **Guardia funcional:** `46190187209` completed SUCCESS, mismo código.
- **CI global:** `46190187384` completed SUCCESS, job `141118978447`, mismo SHA. Gradle BUILD SUCCESSFUL en suites JVM/ensamblado y Android API35.
- **XML originales:** verificador del propio workflow recorrió los reportes originales de Generation, Surface, App JVM y Android instrumentado, validó unicidad de testcase y cero failures/errors/skipped; línea del job: `FARO_W05_A2E_XML_PASS: 83 unique cases`. **83/83 PASS**.
- **Android API35:** SmartCompra DEV aislada en emulador x86_64, `font_scale=2.0` comprobada, instrumentación `S4W05StockReadAccessibilityAndroidTest` SUCCESS. Moto G15 físico NO ejecutado.
- **APK DEV aislada:** `v5/app/build/outputs/apk/v2CoreDev/app-v2CoreDev.apk`, SHA-256 `eed7a408a385cc1c70576477013037b7b2a6175d3ae483652f76e1bec61cc8a4`. CI comprobó identidad `ar.com.faro.alpha.v2coredev`, actividad lanzable única y ausencia de INTERNET, ACCESS_NETWORK_STATE, POST_NOTIFICATIONS, SCHEDULE_EXACT_ALARM, RECEIVE_BOOT_COMPLETED y WAKE_LOCK.
- **Artefacto:** `w05-a2e-global-inventory-xml-apk`, GitHub Actions ID `15281831310`, digest ZIP `sha256:b0e52ed7b634c6aba3c4cf5d72ac61f406af2fd21426ee65124723c4831d3c75`.

### Integridad y cierre de la brecha real

- La prueba global usa **compra real de 10 unidades y recepción real de 7 unidades** mediante hosts Review/Approve/Apply DEV, con dos planes COMMITTED genuinos y recibos distintos en Workspace SQL12. Captura autenticada FBS2v9 preserva recibos y 3 unidades pendientes.
- La misma cadena recorre restore y cutovers journaled SQL12→13→14→15, verifica origen/recibos/stock y realiza reserva, consumo, Undo y liberación desde SQL15, con lecturas de UI, revocación de grant y revisión de ABA. Ya no depende del origen sintético que había impedido cerrar B7 con 67/67.
- RED_FIX6 pasó `CanonicalPreparedPlanEnvelopeVerifier` explícito a captura/replays/cutovers de la prueba y propagó el puerto tipado a SQL15 pre-cutover y cutover Evidence2. Sin verificador explícito el valor por defecto **permanece null/deny-all**; no se debilitaron los controles de fingerprints, quiescence, CAS, receipts ni fail-closed.
- Los workflows antiguos de unidades SQL15 disparados por las rutas tocadas fallaron **en preflight por permiso ajeno de unidades certificadas** (46190187172, 46190187125, 46190187171) antes de ejecutar tests. No se interpretan como regresiones ni reemplazan la CI global específica, que sí pasó.

### Límites y decisión

**W05-A2E = B7 PASS global DEV. W05-A2 = CLOSED DEV** en el alcance SQL12–15 + SmartCompra aislado definido por roadmap; el resto de W05 (por ejemplo A3) no queda certificado por este documento. No se declara instalación o prueba física en Moto G15, ni lanzamiento productivo.

**Siguen OFF:** V2 productiva, pagos, stock real, Auto/Noche, egress de datos no autorizado y APIs pagas. `main`/V4.4 intactos. Permiso de la unidad consumido/BLOCKED. Writer GLOBAL CAS liberado al cerrar la publicación y confirmado por lectura remota.

