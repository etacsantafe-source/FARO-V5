# FARO V5 — D2B0B2B2 · Delta B1–B5: lector real DEV de replay-fences sobre árbol existente

Fecha: 2026-11-30. Rama `work/s3-night-20261102`. HEAD fuente: `c6344c48a2409a7c6f4081a0dd98c03e968967fb`.
Unidad: `S4_W05_A3A1C4J2S1B1D2B0B2B2_EXISTING_TREE_REPLAY_READER_DEV`.
Documento maestro (sin repetir): `docs/v5/FARO_S4_W05_A3_S1B1D2_INTEGRAL_UNIFIED_B1_B5_EXECUTION_CONTRACT_20261130.md`.
**B5: GO CONDICIONAL sólo para B6/B7 del lector DEV JVM Linux/JDK21, tres rutas exactas, sin conexión a PRE/POST ni Android. B5 GLOBAL SQL16 sigue NO-GO.**
**ESTADO DE ESTE DOCUMENTO: B1–B5 documental; pruebas nuevas NO EJECUTADAS; permiso actual BLOCKED.** La autorización requiere guardia documental SUCCESS y permiso READY posterior en commit distinto.

## B1 — evidencia diferencial verificada
- Código actual `FileGenerationReplayFence.kt`, blob `130d05b9203f5cce9273368f38ee124aa8d9e5a2`: `FileGenerationReplayFence(root).isInstalled` construye siempre `DurableRecordDirectory(root/bootstrap/replay-fences)`. No cambiarlo en esta unidad.
- `DurableRecordFiles.kt`, blob `608097f740bcbabf927db13bc18983e74df81c37`: constructor hace `Files.createDirectories`; `readLatest` usa `Path` fuera de descriptor.
- `MaintenancePersistenceCodecs.kt`, blob `8b3ca27732132ef24889c9720c72dc201ca17a62`: envelope FARO v1 con MAGIC/version/length/SHA256; mantener el mismo codec, kind y generationId.
- B7 histórico: D2B0B2A XML3 documenta mkdir y symlink; D2B0B2B1 XML4 en Linux prueba SDS sólo en fixture sintético (CI 46440088943), **no** lector real. No reejecutar D2A/B0A/B0B1/B0B2A/B0B2B1 ni S1A/S1B0.
- Permiso de D2B0B2B1 está `BLOCKED` consumido; no existe READY para D2B0B2B2; writer observado RELEASED época 2488 al inicio. El master no habilita permisos conjuntos.

## B2 — comparación, compatibilidad y reutilización
- V4.4 es referencia de UX Cocina; no ofrece lector seguro SQL16/replay-fences. No trasladar root lease V4.4.
- Reutilizar `GenerationReplayFenceRecord`, `StorageGenerationId`, `MaintenanceOperationKind`, `MaintenancePathIdentity.sha256Hex` y `MaintenanceRecordEnvelope.decode` de V5.
- La instalación original de records usa nombre `fence-<sha256(generationId)>-<sequence 20 dígitos>.bin` y sequence inmutable 1. **Sólo interpretar** ese formato; no invocar constructor mutante de fence para leer.
- Mantener `FileGenerationReplayFence.install` y el ledger intactos. Lector separado sin exportar FileChannel/FileLock, writer, journal, permiso ni testigo de autoridad.

## B3 — alternativas ya investigadas en master y decisión del delta
- USAR / ADAPTAR: `SecureDirectoryStream` Java 21 con child `NOFOLLOW_LINKS` sobre descriptores de root→bootstrap→replay-fences→archivo; sin fallback a Path ante provider sin SDS.
- REUTILIZAR: codec envelope, SHA256 de target y lectura bounded <=64KiB de bytes del archivo.
- DESCARTAR: `readOnly=true` sobre `DurableRecordDirectory`, preflight Path seguido del lector antiguo, nuevos mkdir/CREATE, boolean que autorice PRE/CAS.
- DETECCIÓN (no autoridad): identidad `fileKey`/canonical root pre/post y `unix:nlink==1` del archivo observado; el chequeo por pathname no convierte esto en defensa completa contra cambios concurrentes. No declarar compatibilidad Android por pruebas Linux.

## B4 — contrato exacto para B6/B7 DEV
Clase dueña propuesta: `internal class FileGenerationReplayFenceDevExistingTreeReader(root: Path)`; API sólo `fun isInstalled(kind: MaintenanceOperationKind, generationId: StorageGenerationId): Boolean`.
- Constructor no crea directorios; captura root canónica no simbólica, fileKey existente. En `isInstalled`, verifica identidad anterior y posterior del path, abre root mediante SDS y contrasta `fileKey` del descriptor antes de descendencia.
- Cada subdirectorio se abre relativo al SDS anterior con `NOFOLLOW_LINKS`. Si falta ancestro, hay enlace simbólico, root cambiada, provider sin SDS, tipo anómalo, enlace duro (>1) o registro inconsistente, **falla cerrado con excepción**, sin intentar reparar el árbol.
- Si árbol existe pero el archivo de target no existe, devuelve `false`; si existe, el lector sólo abre `READ|NOFOLLOW_LINKS`, valida longitud, patrón y sequence==1, envelope y kind/target. Nunca publica ni acepta switch.
- No soporta por sí solo anti-TOCTOU absoluto para chequeo externo de nlink; limita utilidad a prueba DEV y no transfiere su resultado a autorización PRE/POST.
- Rutas funcionales exactas autorizables después de permiso:
  1. `v5/maintenance/src/main/kotlin/ar/com/faro/v5/maintenance/FileGenerationReplayFenceDevExistingTreeReader.kt`
  2. `v5/maintenance/src/test/kotlin/ar/com/faro/v5/maintenance/Sql16ReplayFenceExistingTreeReaderT2Test.kt`
  3. `.github/workflows/faro-v5-s4-w05-a3a1c4j2s1b1d2b0b2b2-existing-reader.yml`
- Pruebas nuevas propuestas, todas `@TempDir`, no repetir históricas: original instalado/identidad estable; clase incorrecta/target ajeno; bootstrap ausente y replay-fences ausente sin mkdir; symlink bootstrap y symlink replay-fences; symlink fichero; hardlink fichero; envelope tampered; root cambiada tras construcción. La suite CI dedicada debe inspeccionar XML JUnit **original** y contar tests exactos, no usar log agregado ni éxito inferido.

## B5 — auditoría adversarial y disposición
**GO CONDICIONAL exclusivamente para código NUEVO del lector DEV y sus pruebas/workflow en tres rutas.** Razón: deriva sin efectos de escritura, descriptor Linux fail-closed, compatibilidad de codec comprobable por fixture original, no sustituye el lector viejo ni entra en PRE/POST. STOP antes de código si guardia documental no SUCCESS, permiso anterior no READY exacto, writer ajeno HELD/UNKNOWN, HEAD cambió sin delta revisado o el preflight no aprueba las 3 rutas.
STOP en B7 si prueba de root swap, alias/symlink/hardlink/corrupción falla, XML original ausente, CI o guardia roja, o si se introduce cualquier escritura, fallback Path de autoridad, integración C4J1, CAS, journal, apuntador, SQL16 ACTIVE, Apply o producción.
**NO-GO GLOBAL persistente:** el ledger y otros constructores PRE todavía tienen efectos físicos, owner Maintenance no migra C4J1, cinco caminos ID-only, CAS no-replace/ABA y seguridad Android pendientes. V2 productiva, SQL16 ACTIVE, Apply, pagos, stock real, Auto/Noche, G15, `main` y V4.4 sin modificación.

## Secuencia autorizable
1. Publicar SOLO este delta B1–B5 + puntero de continuidad como commit documental con writer CAS; liberar writer.
2. Verificar guardia `seven-block-evidence` por SHA, emitir READY individual con los tres paths exactos y cinco secciones de evidencia **blob SHA** de este documento; guardia documental independiente.
3. Sólo con READY anterior y preflight PASS adquirir writer, ejecutar B6 en un único commit de código (3 rutas), liberar writer antes de CI.
4. Verificar CI específica + XML originales; auditar B7 y bloquear permiso. Si no se completa, registrar el último estado sin inferir PASS.
