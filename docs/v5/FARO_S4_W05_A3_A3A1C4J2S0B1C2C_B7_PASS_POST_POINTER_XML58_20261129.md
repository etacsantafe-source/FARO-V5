# FARO V5 — W05 A3A1C4J2 S0B1C2C · B7 PASS POST_POINTER runtime witness DEV

Fecha local 2026-11-29. Rama `work/s3-night-20261102`. Unidad `S4_W05_A3A1C4J2S0B1C2C_SQL16_POST_POINTER_RUNTIME_WITNESS_DEV`.
**B7 PASS ACOTADO DEV**, POST_POINTER runtime real leído en fixture aislada. Esto NO autoriza SQL16 ACTIVE, S1, switch/recover/rollback productivo, Apply, stock real, pagos, V2 productiva, Auto/Noche ni G15 físico. S0B1C2 global y A3 global siguen OPEN.

## B7 — aceptación independiente y evidencia original exacta

1. B1–B5 reauditoría GO acotada: `docs/v5/FARO_S4_W05_A3_A3A1C4J2S0B1C2C_POST_RUNTIME_REAUDIT_B1_B5_20261129.md`, blob `4a5b84eaf3f272974e6d9384de700b1ba5ceb17a`, checkpoint `58bcf2d57f21293898a2a9450c8e46375e4fae2f`, guard documental `46324501625` SUCCESS. Primer B1–B5 NO-GO conservado como evidencia histórica, no confundido con aprobación.
2. Permiso independiente READY exact4 publicado antes del código en parent `db2515da6012b615d98fc3fcf8e2250baa24c02f`; guard parent `46324620525` SUCCESS. Preflight del workflow dirigido comprobó parent READY, misma unidad y EXACTAMENTE cuatro rutas modificadas (no control+code mezclados).
3. Código B6 `d9331a8787c703d81d419b6c229083fdec7c25d9`, mensaje con `FARO-UNIT:S4_W05_A3A1C4J2S0B1C2C_SQL16_POST_POINTER_RUNTIME_WITNESS_DEV`; `compare_commits` confirma **cuatro** rutas: C4J1 Cutover (+ método DEV sólo lectura), Graph (+ helper C1 POST interno), test físico POST nuevo (16) y workflow dirigido. No se cambió `FileActiveGenerationPointer`, `GenerationSwitchCoordinator`, `FileBootstrapJournal`, `FileSql16WalIntentLedger`, el clasificador de fases S0B1C2A ni fuente productiva.
4. Guardia obligatoria de código `46324791175`, COMPLETED **SUCCESS**, SHA exacto `d9331a8787c703d81d419b6c229083fdec7c25d9`.
5. CI dirigida `46324791359`, job `141540965287`, COMPLETED **SUCCESS** contra SHA `d9331a8787c703d81d419b6c229083fdec7c25d9`. Parent preflight PASS, Gradle `BUILD SUCCESSFUL in 4m 53s`.
6. La etapa `Verify ORIGINAL JUnit XML four suites, total 58/58` terminó **SUCCESS** y el log original del job contiene:
   - `FaroV5Household16PostPointerRuntimeWitnessTest`: **16 tests, 0 failures, 0 errors, 0 skipped**.
   - `FaroV5Household16BorrowedRootPrePointerWitnessTest`: **14 tests, 0 failures, 0 errors, 0 skipped**.
   - `FaroV5Household16ActiveCompatibleReaderTest`: **12 tests, 0 failures, 0 errors, 0 skipped**.
   - `Sql16PreSwitchPhasePolicyDevTest`: **16 tests, 0 failures, 0 errors, 0 skipped**.
   - TOTAL **58/58 PASS**, nombres de casos únicos con prefijos esperados. Conteos parseados del **XML JUnit real en Actions**, no inferidos por estado verde; el ZIP no fue reparsado fuera del job.
7. Artifact XML original preservado: ID `15335706666`, nombre `w05-a3a1c4j2s0b1c2c-post-original-xml`, no expirado al revisar. Probar suites positivas y negativas con base TempDir auténtica; no mocks de SQL16 o V13.
8. Otros workflows históricos fueron disparados por rutas compartidas; los tres rojos examinados fallaron en sus propios pasos de preflight de permiso anterior (`46324791228` exact2 PRE, `46324790977` exact6 legado, `46324791204` exact4 anterior), NO en los 58 XML de esta unidad. No se declara CI global de todos los workflows en verde; se certifica sólo el alcance de esta unidad.

### Contrato POST comprobado y alcance remanente

- **CAS únicamente en el TEST nuevo:** el setup genera J1/INTENT/recibo físico originales; con journal `SWITCH_PREPARED`, el test publica físicamente target SQL16 por `FileActiveGenerationPointer.compareAndSet` sólo bajo `@TempDir`, recreando el crash entre puntero y journal. Se prueban luego fases `SWITCHED` y `HEALTH_VERIFIED`. Ningún método funcional S0B1C2C efectúa CAS, `journal.compareAndSet` ni activa SQL16.
- C4J1 POST observa bajo el MISMO FileLock root y gate, autentica la V13 original y ticket SHA, exige `Sql16PreSwitchPhasePolicyDev.classify == POST_POINTER_RUNTIME_WITNESS_REQUIRED` para fase/op/full pointer `origin.sequence + 1`, revalida journal/foreground/host/lease y receipt físico de cinco stores/Kitchen en los bordes. La función devuelve `POST_OBSERVED_DEV_ONLY`, no token reusable ni `preSwitchAdmission=true`.
- Negativos originales del POST incluyen falta de CAS, operación foránea, passphrase incorrecta, foreground/owner revocados, ABA de target con misma ID y secuencia distinta, journal mutado a mitad de lectura, recibo corrupto, WAL material y segundo root lease; la suite de política previa conserva regresión de `materialWritesAccepted`/replay fence. S0B1C2C NO prueba el coordinador general después de escrituras.
- El coordinador S1 actual compara algunos `generationId` sin secuencia. Debe reauditarse con full pointer para switch/recover/rollback y `GenerationPreSwitchAdmissionPort` ligadas a operationId antes de habilitar S1. No convertir el testigo POST ni los 58 XML en autoridad de cutover.

### Disposición

**S0B1C2C B7 PASS scoped DEV, 58/58 XML originales.** Consumir permiso READY -> BLOCKED; registrar `last_code_review` PASS exacto; actualizar puntero con siguiente trabajo S0B1C2 global/S1 B1–B5 fase-aware independiente y writer RELEASED tras checkpoint. Cualquier modificación funcional adicional requiere permiso propio. No repetir S0B1C2A/B/C certificados, W1/W2/W3 ni A1/A2.
