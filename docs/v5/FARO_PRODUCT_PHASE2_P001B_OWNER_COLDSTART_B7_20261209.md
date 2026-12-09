# FARO V5 · Producto Primero · P0-01B/B1 · B7 PASS DEV acotado

## B7 — Resultado y evidencia original

Unidad `S4_PRODUCT_FIRST_F2_P001B_COLDSTART_D08_RECENTS_DRAFTS_DEV`. Producto `ar.com.faro.alpha.productfirstdev`. B6 Kotlin `cf74928492d407b03304d28478e593d7d018d334` (siete rutas exactas autorizadas). HEAD exacto de CI `fbb35ca05b62c9373035cdeaa53e0d853fe6e321`, [guardia SUCCESS](https://github.com/etacsantafe-source/FARO-V5/actions/runs/48217272802).

- [CI dirigida 48217272849, intento 2](https://github.com/etacsantafe-source/FARO-V5/actions/runs/48217272849/job/148009333091) SUCCESS: **8 JVM + 3 Android API35 = 11/11** originales, sin failures/errors/skipped. [ZIP original 16244591803](https://github.com/etacsantafe-source/FARO-V5/actions/runs/48217272849/artifacts/16244591803) descargado, validado por SHA-256 y source SHA interno.
- ZIP SHA-256 `f62c2fb8e41aa103ff670ff2b6c232b9370fd4bdc3863a5d0512feb4c6c3de46`; APK exacta de pruebas SHA-256 `c80eb996f56541c6135df161cb64874029d2196c9b2586a4daf27462c187ee7f` (hash del manifiesto de evidencias, sin distribución/instalación en teléfono).
- `TEST-ar.com.faro.v5.workspace.ConversationColdStartPolicyTest.xml` SHA-256 `12d460d0604b6fabbae3d4a2f09c9a685a8a5ce1125bd8f78fbab15e7b0e9e32`.
- `TEST-test(AVD) - 15-_app-.xml` SHA-256 `18d13fb2d05614e8e35339a6f8ff9c1578cb55f5191e412ef58c01eed2c0fec0`.
- En emulador desechable se registró PID 4772 → 4842 tras `force-stop` del target DEV, con resultados originales de los pasos antes y después: dos conversaciones, reutilización de la más reciente vacía, borrador anterior intacto.

En Workspace virgen no se crea un chat al abrir: se conserva «Empezar una conversación». D08 en aperturas posteriores evalúa el último no archivado, incluidos fijados sin sesgo de cupo, y sólo lo reutiliza si no tiene mensajes, borrador guardado ni Review pendiente. Comando único del owner, replay sin reactivar el chat antiguo, y recencia monótona en el envío real de ProductFirst. Las pruebas demuestran rollback ante revocación, preservación de borrador y exclusión de duplicados entre intenciones concurrentes en el owner. No se reclama la garantía interproceso del writer global a partir del test JVM; la prueba Android de PID demuestra reapertura real y persistencia.

Correcciones de CI: [Metaspace](https://github.com/etacsantafe-source/FARO-V5/actions/runs/48215164074) y [líneas del action ejecutadas en shells separados](https://github.com/etacsantafe-source/FARO-V5/actions/runs/48215915694), ambos corregidos sólo en workflow tras B7 RED_FIX/READY independiente. El primer intento de la CI final recibió HTTP 429 de Maven Central; se reintentó una vez el mismo SHA, sin modificar código ni relajar pruebas.

## Continuidad y límites

P0-01A 6/6 y G0 14/14 anteriores se conservan; no se reejecutaron. Sin Moto G15, W11 físico, producción, Auto/Noche, APIs pagas ni otros owners. El default legacy conserva la semántica comprobada en el caso dirigido; no se reclama recertificación general de W11.

Este B7 cubre P0-01B/B1. Sigue P0-01B/B2: recorrido visual de siete recientes no fijados, fijados fuera del cupo, Ver todos/Ocultar, archivados y reapertura de borrador. B2 comienza READ_ONLY; si el delta exige código, permiso exacto independiente. P0-02/03/04 siguen en preparación documental. Permiso consumido BLOCKED; writer esperado RELEASED época 3675, verificar checkpoint y guardia remotos.
