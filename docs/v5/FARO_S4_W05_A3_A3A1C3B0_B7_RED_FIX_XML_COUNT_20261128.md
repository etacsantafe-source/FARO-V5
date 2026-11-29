# FARO V5 — A3A1C3B0 B7 RED_FIX2 · conteo del validador XML

## B7 — RED_FIX (no PASS de workflow)
- Código funcional `fd3b451d15d5c3936768e478a391d9fdcba9ab60`, same-unit RED_FIX1 dentro de Graph/Replay/workflow.
- Guardia `46204043468` SUCCESS; preflight del subconjunto aprobado PASS.
- CI dirigida `46204043444`: **FAILURE GLOBAL**, aunque `:store:generation:test` terminó SUCCESS y se ejecutaron los dos test suites sin fallos. Validación original: `FaroV5Household16SealedFiveStoreReadbackTest` = 4/4 PASS; `FaroV5Household15V12StagedReplayTest` = 19/19 PASS (atributos XML `(19,0,0,0)`). El workflow usaba una constante errónea de 15 para esta suite histórica; su validador detuvo el job por AssertionError. No atribuir resultado global SUCCESS.
- Artefacto de XML originales, **sí subido**: id `15286903675`, ZIP SHA256 `92ab0db2be4b772c0647973e3e98c9f177fc5e8abb81c06b9a2dd0f531dae235`; size 1902 bytes. Los XML no fueron modificados para ajustar el conteo.
- Causa comprobada: la suite histórica contiene 19 casos, no 15. Ajustar solo el número esperado en `.github/workflows/faro-v5-s4-w05-a3a1c3b0-sql16-five-store-readback.yml`, de `15` a `19`. El valor de 4 casos nuevos permanece.

## Puertas
- **RED_FIX de la misma unidad**: permiso READY exact5 sin ampliar rutas; modificar sólo el workflow y probar el SHA nuevo. Mantener código de producción y las pruebas intactas.
- Requiere nueva CI dirigida SUCCESS, XML originales 4/4 + 19/19, guard SUCCESS, B7 final independiente y permiso consumido.
- No reenviar una CI del SHA viejo como sustituto. Sin Android/G15, cutover, Apply, stock real, V2 productiva, pagos, Auto/Noche o main/V4.4/S2.
