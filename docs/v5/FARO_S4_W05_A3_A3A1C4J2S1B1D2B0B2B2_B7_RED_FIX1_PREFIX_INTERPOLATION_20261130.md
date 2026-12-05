# FARO V5 — D2B0B2B2 B7 RED_FIX1 · prefijo no interpolado en lector DEV

Fecha 2026-11-30, rama `work/s3-night-20261102`, código auditado `53ad5dbfae1809b2739ef667eb0dffc10f797f28`.
Unidad: `S4_W05_A3A1C4J2S1B1D2B0B2B2_EXISTING_TREE_REPLAY_READER_DEV`. B1–B5 original diferencial `docs/v5/FARO_S4_W05_A3_A3A1C4J2S1B1D2B0B2B2_EXISTING_TREE_REPLAY_READER_DELTA_B1_B5_20261130.md`.
**Disposición: B7 RED_FIX (NO PASS), misma unidad y mismo scope tres rutas. SQL16 ACTIVE/PRE/POST/CAS NO-GO.**

## B7 — evidencia independiente y causa acotada
- Guardia de código `46446002056`: SUCCESS, SHA exacto `53ad5dbfae1809b2739ef667eb0dffc10f797f28`, permiso READY exact3 en padre.
- CI JVM Linux JDK21 `46446002213`: **FAILURE**, compilación `:maintenance:compileKotlin` y `:maintenance:compileTestKotlin` SUCCESS; `:maintenance:test` ejecutó **11 pruebas, 5 FAILED, 6 no fallidas**. No se ejecutó verificador final de XML verde.
- Logs GitHub Actions del job `141943471506`: las fallas corresponden a `OriginalFenceRoundTripAndUnmodifiedTree`, `FenceSymlinkRejected`, `HardlinkRejected`, `CorruptEnvelopeRejected`, `MalformedRecordFilenameRejected`. No afirmar PASS de lectura ni rechazos afectados.
- Artefacto original XML JUnit subido por Actions: `15392855356` (`faro-s1b1d2b0b2b2-original-junit-xml`). Este checkpoint se apoya en el log GitHub del ejecutor para 11/5; **el XML original está archivado, pero sus bytes no se han inspeccionado independientemente en este documento**.
- Causa reproducible estática en `FileGenerationReplayFenceDevExistingTreeReader.kt`: `"$"+"prefix-"` construye literalmente el texto `$prefix-`, no el valor de la variable `prefix`; el escaneo ignora registros propios y retorna false sin examinar envelope, symlink, hardlink ni filename inválido. No es defecto del codec ni del provider SDS.
- El workflow de primera implementación requiere exactamente 3 archivos cambiados en cada commit; para RED_FIX limitado a 2 archivos debe aceptar 1–3 cambios, verificando **cada** ruta contra el permit exact3 y manteniendo preflight contra el padre. No ampliar conjunto de rutas.

## B1–B5 diferencial revisado por fallo
B1: código, guardia y log respaldan la causa literal; archivo afectado único en lectura y workflow preflight exact-count. B2: codec, raíz, owner, RESTORE/RESET y pruebas previas se preservan. B3: alternativa elegida es concatenar `prefix + "-"`, sin reescribir codec ni habilitar Path fallback. B4: reemplazar sólo dos expresiones en reader; ajustar un preflight del workflow para permitir subconjunto no vacío de los tres paths; ejecutar las mismas 11 pruebas nuevas sin reejecutar suites históricas. B5: **GO para RED_FIX1 de la misma unidad**, sin nuevo permiso global; STOP si otra hipótesis falla, si ROOT/NLINK/NOFOLLOW se relaja, si CI roja persiste o si el scope crece.
 
## Condiciones de reintento
1. Registrar esta B7 RED_FIX en `last_code_review` del permiso READY (mismo `unit_id` y `sha` anterior), guardia documental SUCCESS y writer CAS.
2. Solo modificar `v5/maintenance/src/main/kotlin/ar/com/faro/v5/maintenance/FileGenerationReplayFenceDevExistingTreeReader.kt` y `.github/workflows/faro-v5-s4-w05-a3a1c4j2s1b1d2b0b2b2-existing-reader.yml`.
3. Volver a ejecutar preflight y CI **sobre nuevo SHA**, verificar XML original 11/11, sin afirmar PASS por logs anteriores. Si verde, emitir B7 PASS scoped y consumir permiso.
4. DEV Linux únicamente; NO SQL16 ACTIVE, V2 productiva, Apply, pagos, stock real, Auto/Noche, G15, `main` ni V4.4.
