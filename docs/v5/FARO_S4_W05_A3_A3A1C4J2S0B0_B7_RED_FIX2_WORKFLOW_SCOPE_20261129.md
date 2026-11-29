# FARO V5 — S0B0 B7 RED_FIX2 · preflight demasiado amplio

Fecha 2026-11-29. Unidad `S4_W05_A3A1C4J2S0B0_SQL16_WAL_INTENT_LEDGER_DEV`. Code SHA `2926584ddb367763d213d14a43f4e4a05daf6f8e`. **B7 RED_FIX2, NO PASS**.

## B1 — evidencia y límites
Código RED_FIX1 `2926584ddb367763d213d14a43f4e4a05daf6f8e` corrige companion duplicado dentro del archivo de maintenance; solo se modificaron clase + workflow. Guardia del código `46280665764` SUCCESS (SHA exacto).
CI dirigida `46280665739` COMPLETED FAILURE, job `141401859614`: falla el primer paso de permisos **antes de Gradle** con log `FARO_PROTOCOL_GATE_STOP: STOP: file outside preaudited unit: v5/store/generation/src/test/kotlin/ar/com/faro/v5/generation/FaroV5Household16WalIntentLedgerTest.kt`. No existe JUnit XML para este código en este run, no declarar 8/8.

## B2 — causa raíz y reutilización
El RED_FIX1 tuvo permiso READY exact2 (fuente + workflow). El workflow se corrigió a `changed count = 2` pero su invocación del gate todavía incluía `--path` del test inalterado, fuera de ese permiso. Se preserva la clase (único companion) y las 8 pruebas sin editar. El guard previno correctamente un scope no autorizado; no es fallo del SQLite, ticket, WAL ni de los tests.

## B3 — solución comparada
A) Ampliar el permiso a tres rutas sin cambiar archivos: DESCARTADO, concede más autoridad que la mínima y confunde cambios reales con paths declarados.
B) Ajustar el preflight para incluir solo el archivo modificado en el próximo commit: USAR. Mantiene validación del permiso exact1, B7 RED_FIX2 de la misma unidad y ningún código funcional principal adicional.
Documentación interna `scripts/quality/faro-protocol-gate.py`: `--path` exige que TODOS los paths declarados estén autorizados por el permiso padre; no debe incluir tests no modificados cuando el permiso de corrección es exact1.

## B4 — mínimo exact1
Única ruta permitida: `.github/workflows/faro-v5-s4-w05-a3a1c4j2s0b0-wal-intent.yml`.
- Validar parent READY y `last_code_review.result=RED_FIX` con SHA `2926584ddb367763d213d14a43f4e4a05daf6f8e`.
- Exigir un único archivo modificado (workflow), `paths.length=1` y preflight `--path` SOLO ese workflow.
- Renombrar el paso a `Verify READY parent exact1`, no editar `:store:generation:test`, test `WalIntentLedgerTest` ni XML exact8.
- No modificar fuente Kotlin ni contrato del recibo. GitHub Actions debe ejecutar las 8 pruebas existentes tras preflight.

## B5 — adversariales y condición de cierre
Guard documental SUCCESS antes del code commit; el padre READY exact1 precede a la escritura. Commit `FARO-UNIT` de la misma unidad, writer GLOBAL CAS, liberar antes de CI; confirmar workflow preflight PASS, compilación, XML JUnit original (8,0,0,0), guard SUCCESS y artefacto XML. Otra falla real exige RED_FIX adicional con causa nueva, no reintentar por inercia. V2 productiva, SQL16 ACTIVE/cutover, stock real, pagos, G15 y Auto/Noche OFF.

## B7 — disposición
**RED_FIX2 verificado**, SHA `2926584ddb367763d213d14a43f4e4a05daf6f8e` y CI `46280665739` FAILURE preflight out-of-scope. Solo se autoriza corregir workflow exact1; no declarar B7 PASS ni realizar S0B1.
