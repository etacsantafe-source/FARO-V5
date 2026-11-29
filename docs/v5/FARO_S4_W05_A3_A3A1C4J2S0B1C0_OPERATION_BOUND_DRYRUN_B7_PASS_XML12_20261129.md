# FARO V5 — W05 A3A1C4J2S0B1C0 · B7 PASS — operación ligada al mismo lease (DEV-only)

Fecha: 2026-11-29. Rama `work/s3-night-20261102`.
Unidad `S4_W05_A3A1C4J2S0B1C0_SQL16_OPERATION_BOUND_ADMISSION_DRYRUN_DEV`.
Código B6: `bd04d1d14229643dbd1b5a56cf40e175be5ad6a6`.

## B7 — revisión final independiente, alcance real
**PASS SCOPED DEV exclusivamente para inspección dry-run, NO preSwitchAdmissionPort ni ACTIVE16.**
1. B1–B5 en `docs/v5/FARO_S4_W05_A3_A3A1C4J2S0B1C0_OPERATION_BOUND_DRYRUN_B1_B5_20261129.md`, blob `d7c0d1db64408de369fa81968d7e66bac0172470`; checkpoint de auditoría `6758865cb1538a87dad0636f08d6aeed701e119d`, guard documental `46305955151` COMPLETED SUCCESS.
2. Permiso individual READY exact3 `f3055042114eb6ed1532193b4e772700631a5d08`, guard `46306144068` COMPLETED SUCCESS. Código B6 cambió **exactamente** las tres rutas aprobadas (diff verificado del commit):
   - `v5/store/generation/src/main/kotlin/ar/com/faro/v5/generation/FaroV5GenerationStoreGraph.kt`
   - `v5/store/generation/src/test/kotlin/ar/com/faro/v5/generation/FaroV5Household16OperationBoundDryRunTest.kt`
   - `.github/workflows/faro-v5-s4-w05-a3a1c4j2s0b1c0-operation-bound-dryrun.yml`.
3. CI dirigida `46306269123` COMPLETED SUCCESS SHA exacto `bd04d1d14229643dbd1b5a56cf40e175be5ad6a6`, job `141482198436` COMPLETED SUCCESS. Logs GitHub verificados: `FARO_PROTOCOL_PREFLIGHT_PASS` en el paso exact3, **BUILD SUCCESSFUL in 3m 27s**, etapa `Verify original JUnit XML exact12 clean` SUCCESS, salida `S0B1C0_OPERATION_BOUND_DRYRUN_XML_PASS (12, 0, 0, 0)`. El workflow no fabricó contadores: parsea el archivo de resultados de Gradle y exige los 12 nombres `c4j2s0b1c0` únicos.
4. XML JUnit original preservado en artifact `15328066365`, nombre `w05-a3a1c4j2s0b1c0-operation-bound-dryrun-original-xml`, GitHub reporta 892 bytes, no expirado al cierre de esta auditoría.
5. Guardia de código `46306269058` COMPLETED SUCCESS, SHA exacto B6. No confundir el ruido de workflows históricos activados por la ruta común Graph con la CI dirigida; no se certifican globalmente todos esos workflows, sólo esta unidad y guardia obligatoria.
6. Writer del commit B6 RELEASED, época 2383, ref remoto verificado `4ae5431ce775a010299b77af54a22e10c7d6d3f7`. Para registrar B7, consumir permiso, actualizar puntero y **liberar el nuevo writer** al acabar.

### Contrato certificado
- La nueva función internal `inspectSql16OperationBoundDryRunDevOnly` toma el **mismo** root lease e INTENT original; valida el recibo S0B1B ya existente, vuelve a abrir los cinco archivos SQLite físicos canónicos con `ActiveSqlitePreflight.requireAll` + lectura Kitchen WAL-aware sin `immutable=1`, vuelve a validar el recibo y cada fence, y devuelve únicamente `OPERATION_BOUND_DRY_RUN_DEV_ONLY`.
- No publica nuevo recibo, no cambia journal/BootstrapPhase, SQL15 sigue seleccionado, `materialWritesAccepted=false`, replay fence SQL16 ausente, ningún Apply ni stock.
- Negativas certificadas: recibo ausente o alterado, operación ajena, ABA de secuencia del puntero, root lease ocupado, owner revocado antes/después de lectura, sidecar WAL con frames, ticket J1 alterado, symlink de journal y relectura idempotente sin registro duplicado.
- La prueba reutiliza únicamente la fixture legítima de J1/SQL15/SQL16; no reejecuta las 14 pruebas históricas de S0B1B.

### Límites explícitos y siguiente puerta
S0B1C0 **NO** certifica un lector `householdActive16DevReadOnly` en `RealityStore` (no existe todavía), ni el `GenerationPreSwitchAdmissionPort.canOpenAsActive` asociado de forma segura a operationId/puntero/lease. No certifica retorno de `true` al coordinador, pointer CAS, `SWITCH_PREPARED`, crash post-switch, runtime ACTIVE16, rollback, stock real, pagos, APK, Android API35 ni G15. SQLite multi-DB no es transacción global; el lease + quiescence no transforma el dry-run en atomicidad cross-store.

**Siguiente:** S0B1C1 nueva preauditoría B1–B5 para lector ACTIVE16 WAL-aware read-only realmente distinto de SEALED, con identidad de operación/fence; S0B1C principal permanece NO-GO y S1 switch OFF. Antes de código, nuevo READY individual después de auditoría adversarial. No repetir S0A/S0B0/S0B1A/S0B1B/S0B1C0.

**Disposición: B7 PASS SCOPED DEV XML12/12.** Consumir READY a BLOCKED, actualizar puntero, verificar guardia final, liberar writer.
