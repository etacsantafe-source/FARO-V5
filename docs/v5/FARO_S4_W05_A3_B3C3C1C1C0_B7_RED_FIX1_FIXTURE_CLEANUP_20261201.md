# FARO V5 — B3C3C1C1C0 B7 RED_FIX1: importación explícita del cleanup de fixture
Fecha 2026-12-01. Código B6 `74982e3301d3f4e2859b95aa58a293a8ead29f2c`; unidad `S4_W05_A3_B3C3C1C1C0_CROSS_DB_EPOCH_TEST_ONLY`.
**B7 RED_FIX, no PASS; la CI `46721078245` FAILURE y la guard `46721078262` SUCCESS son distintos.** No declarar un avance de seis pruebas hasta nueva CI/XML. Mantener owner Maintenance B5 NO-GO.

## B1 — evidencia de fallo original
La B1–B5 de C1C1C0 está en `docs/v5/FARO_S4_W05_A3_B3C3C1C1C0_CROSS_DB_EPOCH_TEST_DELTA_B1_B5_20261201.md` (blob `86a09c39c32ce7547c22dddde555fd877dba6a7e`). Guard documental `46720475540` SUCCESS, permiso READY exact2 sobre padre `00f896286c58048fa3ca1ed62a8a0cabccc8132a`, guard READY `46720761198` SUCCESS; B6 commit `74982e3301d3f4e2859b95aa58a293a8ead29f2c` altera solo script y workflow con FARO-UNIT y pasa preflight original. CI `46721078245` job `142906370657` terminó FAILURE: seis casos ERROR en setUp antes del primer assert. Log: `base.SqliteWalSandboxTest.setUp(self)` llama `self.addCleanup(self.close_writers)` y la subclase `CrossDbEpochGuardTest` no implementó `close_writers`. Mensaje exacto `AttributeError: 'CrossDbEpochGuardTest' object has no attribute 'close_writers'`. El XML original de la CI fallida no acredita nada; no se repiten C1C0 ni C1C1B.

## B2 — comparación y reutilización
El test precedente B3C3C1C1B ya asignaba `close_writers = base.SqliteWalSandboxTest.close_writers`, reutilizando el cleanup para mantener WAL abierto en test y cerrar conexiones en tearDown. Esta es la reparación mínima. V4.4 no tiene un test equivalente; ninguna modificación a producción se justifica.

## B3 — alternativas
A) copiar nuevamente fixture completo: DESCARTAR, duplicaría bases. B) heredar de `SqliteWalSandboxTest`: DESCARTAR en esta unidad para evitar que unittest recoja tests de matriz certificada. C) asignar en la subclase `close_writers = base.SqliteWalSandboxTest.close_writers`: USAR, exactamente una línea, sin cambiar aserciones o matriz. D) retirar cleanup: DESCARTAR, rompería cierre de conexiones.

## B4 — delta exacto y aceptación
Modificar únicamente `scripts/v5/test_b3c3c1c1c0_cross_db_epoch_guard.py`, dentro de `class CrossDbEpochGuardTest(unittest.TestCase)`, agregar `close_writers = base.SqliteWalSandboxTest.close_writers` antes de `def setUp`. Workflow no se cambia. Ejecutar CI nueva exact SHA, seis XML originales con 0 failures/errors/skips, seis nombres únicos, artifact upload y guard de protocolo. Si aparece otro fallo, nueva auditoría B7 RED_FIX específica, no ensayo ciego. Commit con `FARO-UNIT:S4_W05_A3_B3C3C1C1C0_CROSS_DB_EPOCH_TEST_ONLY`.

## B5 — preauditoría del RED_FIX
**GO condicional para única ruta TEST_ONLY** luego de nueva guard documental y permiso READY exact1; NO permiso productivo, NO tocar fixture base C1C0 ni C1C1B o workflow C1C1C0. No habilitar SQL16 ACTIVE, PRE/POST, Maintenance owner, Apply, pagos, stock, V2 productiva ni Auto/Noche. No probar en G15.

## B6 — no reejecutado
B6 previo fallo al preparar fixtures; la reparación no está aplicada en este checkpoint. CI de corrección NO RUN.

## B7 — RED_FIX, evidencia y disposición
CI falló con ERROR6 antes de asserts por missing cleanup callback. Guardia previa del commit código `46721078262` SUCCESS, por tanto no es fallo de autorización. Se consume permiso anterior a BLOCKED y se registra `last_code_review.result=RED_FIX` del MISMO `unit_id`. Próxima acción única: guard de esta auditoría, READY exact1 y reparar una línea. Sin reclasificar B7 histórico de otras unidades.
