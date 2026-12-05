# FARO V5 — S0B0 B7 RED_FIX1 · Kotlin companion duplicado

Fecha 2026-11-29. Unidad `S4_W05_A3A1C4J2S0B0_SQL16_WAL_INTENT_LEDGER_DEV`. Código fallido `856926590e335997e4b2c9a1d2fbdc0093af152d`. El cambio B6 inicial no tiene PASS; test XML **NOT_GENERATED**.

## B1 — fallo verificado
- Guard código `46280262639` SUCCESS al SHA exacto `856926590e335997e4b2c9a1d2fbdc0093af152d`, 3 rutas funcionales con padre READY.
- CI `46280262717` COMPLETED FAILURE, job `141400594496`, paso `JVM S0B0 durable WAL intent tests` falló ANTES de ejecutar JUnit.
- Log original: `:maintenance:compileKotlin FAILED`, `Kotlin compiler: REDECLARATION` con `Conflicting declarations: companion object Companion : Any`, archivo `FileSql16WalIntentLedger.kt` línea 270. `BUILD FAILED` y sin XML ni artefacto de pruebas. No inventar contador PASS.

## B2 — causa precisa y no repetir
La clase nueva declara `private companion object` para los helpers `sha/hex/singleLink` y un segundo `companion object` para `acquire`. Kotlin permite un único companion por clase. Corrección: fusionar helpers y `acquire` en un único `companion object`, con visibilidad privada de helpers y `acquire` público. Conservar todos los contratos y las ocho pruebas ya escritas; NO reauditar J1, S0A ni CI históricos.
El workflow publicado verificaba exactamente 3 rutas en el commit inicial. La corrección solo cambia 2 rutas (fuente + workflow), así que el workflow debe exigir **exact2** y corroborar RED_FIX del padre; si se dejara el validador exact3, produciría falso rojo después de arreglar Kotlin.

## B3 — alternativas y decisión
La gramática de Kotlin/JVM no permite dos companions anónimos en una clase. Alternativas: mover helpers a un objeto top-level (más superficie y menor encapsulamiento), o fusionarlos en el único companion (USAR, menor delta). Documentación Kotlin: https://kotlinlang.org/docs/object-declarations.html#companion-objects . No sumar librerías ni modificar el esquema SQLite; el error es de declaración, no del protocolo WAL.

## B4 — cambio mínimo autorizado propuesto (sujeto a nuevo guard)
Archivos EXACT2:
1. `v5/maintenance/src/main/kotlin/ar/com/faro/v5/maintenance/FileSql16WalIntentLedger.kt`: un único companion; ninguna modificación de firmas de `prepareIntent`/`inspectIntent`, de ticket J1 o contrato de intent.
2. `.github/workflows/faro-v5-s4-w05-a3a1c4j2s0b0-wal-intent.yml`: validar parent READY, revisión RED_FIX SHA `856926590e335997e4b2c9a1d2fbdc0093af152d`, 2 rutas exactas, conservar JVM y XML original exact8.
El test `FaroV5Household16WalIntentLedgerTest.kt` NO SE TOCA. Preparación B1–B5 original `FARO_S4_W05_A3_A3A1C4J2S0B0_WAL_INTENT_LEDGER_B1_B5_20261129.md` blob `ac2c9aa03b59ea7b8bbf641860147122ab9c3ad8` sigue válida para este delta.

## B5 — audit adversarial
- Prohibido mezclar doc/permit con fuente funcional; nuevo READY exact2 ANTES de código. Guard documental obligatorio.
- Después de RED_FIX, CI código exacto debe pasar compilador, luego los 8 JUnit con XML original (8,0,0,0), workflow y guard SUCCESS. Ningún test sintético reemplaza original.
- Si hay otra falla independiente, documentar B7 RED_FIX2, inspeccionar la causa y limitar rutas; no mover código por ensayo/error.
- Preserve stop: SQL16 ACTIVE, switch, stock real, pagos, V2 productiva, Auto/Noche, Android físico OFF. Writer CAS liberado entre commits/CI.

## B7 — disposición
**RED_FIX confirmado por compiler, NO PASS**, unidad `S4_W05_A3A1C4J2S0B0_SQL16_WAL_INTENT_LEDGER_DEV` y SHA `856926590e335997e4b2c9a1d2fbdc0093af152d`. No reusar READY del commit inicial. Autorizar solo exact2 tras nueva guard documental.
