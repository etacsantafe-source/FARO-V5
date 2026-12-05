# FARO V5 — H2 · Despacho de workflows históricos W05/W06/W07 · B1–B5
Fecha 2026-12-04. Unidad S4_W06_W07_H2_LEGACY_SCOPE_DISPATCH_DEV. Base 1c1b44e09917e7df3147793b16f0f764d0e53f4f. Alcance de hardening DEV de CI únicamente. El paquete actual cambia 13 workflows históricos demostrablemente afectados, más 1 test Python y 1 CI exclusiva. No modifica código de producto, permisos monetarios, motores SQL ni guardia global.

## B1 — Evidencia y defecto
W06 B7 20/20 originales sobre código d17dc438, CI 47430932186 SUCCESS; W07 global B7 25 tests actuales + 10 originales reutilizados, CI 47454060364 SUCCESS y guardia 47454060288 SUCCESS. En SHA intermedio W07 ff275c7a los workflows antiguos W06-3C (47453791516), W06-3D (47453791638), W05 A3A1C3B1 (47453791442), W06-3A (47453791470), W06-3E4C (47453791512) y otros fallaron en step `Verify exact scope and READY parent`, antes de ejecutar JUnit. Sus `on.push.paths` incluyen fuentes/tests compartidos que W07 modifica por otra unidad; cada preflight interno exige un FARO-UNIT anterior específico que no corresponde a W07. También hubo W07-B+C fallido. Es ruido rojo del despacho, NO evidencia de fallo funcional de los JUnit históricos. Guardia global siempre sigue ejecutándose y no tiene este defecto.

## B2 — Reutilización
Conservar B7 de W05/W06/W07 y sus XML originales, no re-ejecutar tests cerrados sin impacto justificado. No alterar `scripts/quality/faro-protocol-gate.py`, `.github/workflows/faro-v5-protocol-guard.yml`, B1–B7, writer CAS, permisos de Household/Finance, SQL16 ni protección de rama. Reutilizar `FARO_PACKAGE_PRODUCTION_PILOT_V1_20261201.md` para paquete de 15 rutas exactas, test-only.

## B3 — Alternativas
A) Desactivar workflows viejos o quitar preflight: RECHAZADO, debilita controles de publicación.
B) Editar `on.paths` para limitar a la ruta del workflow: RECHAZADO, pierde observabilidad al modificar código compartido.
C) Agregar gate de JOB `if: contains(github.event.head_commit.message, 'FARO-UNIT:<unidad histórica>')` y mantener preflight intacto, más nuevo CI que valide las 13 coincidencias: ELEGIDO. Los workflows continúan definidos para los mismos paths, pero ejecutan su job sólo para la unidad que pueden autorizar. El gate global y la aceptación integral del módulo siguen siendo indispensables. NO usar `always()` para evitar gate ni usar condition en guardia global.

## B4 — Unidad, rutas, pruebas y salida
Rutas exactas (15), sin globs:
- `.github/workflows/faro-v5-w06-sql16-material-wal-restore.yml`
- `.github/workflows/faro-v5-w06-sql16-authenticated-wal-restore.yml`
- `.github/workflows/faro-v5-w06-sql16-pinned-host.yml`
- `.github/workflows/faro-v5-s4-w05-a3a1c3b1-v13-sql16-staged-replay.yml`
- `.github/workflows/faro-v5-w06-dev-undo-full-stage.yml`
- `.github/workflows/faro-v5-w06-sql16-crash-recovery.yml`
- `.github/workflows/faro-v5-w06-dev-undo-authenticated-stage.yml`
- `.github/workflows/faro-v5-w06-sql16-root-witness.yml`
- `.github/workflows/faro-v5-w06-sql16-restore.yml`
- `.github/workflows/faro-v5-w06-sql16-final-authorization.yml`
- `.github/workflows/faro-v5-w06-dev-final-finance-revoke.yml`
- `.github/workflows/faro-v5-w06-dev-matrix-intake.yml`
- `.github/workflows/faro-v5-w07-paid-cash.yml`
- `scripts/v5/test_faro_legacy_workflow_dispatch_h2.py`
- `.github/workflows/faro-v5-w06-w07-legacy-dispatch-h2.yml`
Cada workflow original debe conservar exactamente el `unit=<unidad>` existente y su preflight. Agregar a nivel job (no steps) el `if` de esa unidad. Nueva prueba Python stdlib inspecciona 13 archivos, extrae unit literal y job `if`, exige correspondencia exacta, `on: push`, `Verify exact scope`, y evalúa simulaciones local unit-match vs mismatch; prueba al menos dos casos por archivo y rechazo de mutation de una condición. CI H2 en el SHA exacto verifica permiso padre, ejecuta la prueba y genera XML original JUnit/unittest si es posible, sin Android/G15 ni código SQL. Sus resultados no recertifican el funcionamiento de los tests W06.

## B5 — Adversarial y decisión
GO condicionado para reparación de ENRUTAMIENTO CI en las 15 rutas exactas. Exigir guardia de preauditoría SUCCESS antes de emitir READY en commit separado, luego preflight, writer CAS, B6 único con FARO-UNIT, escritor RELEASED antes de CI, CI H2 PASS y guardia del SHA B6 SUCCESS, B7 con evidencia original y pointer de continuidad. RED_FIX dentro de misma unidad si falla. No se permitirá reducir cobertura de producto sin una suite W08 de impacto propia. Branch `protected=false` y required-status sigue pendiente de configuración administrativa: esta reparación no prueba enforcement del servidor. V2/SQL16 productivos, Auto/Noche, pagos reales, stock real y Android físico OFF.
