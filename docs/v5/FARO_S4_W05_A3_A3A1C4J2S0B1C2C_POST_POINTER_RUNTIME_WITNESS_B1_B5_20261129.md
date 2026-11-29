# FARO V5 — W05 A3A1C4J2 S0B1C2C · POST_POINTER runtime witness · B1–B5

Fecha local: 2026-11-29. Rama: `work/s3-night-20261102`.
Baseline auditado: `32b5fb00a7b0f91f13bef83c3986290fc240e64f`.
Unidad candidata: `S4_W05_A3A1C4J2S0B1C2C_SQL16_POST_POINTER_RUNTIME_WITNESS_DEV`.

**Disposición: B1–B5 documentales, B5 NO-GO para código/READY todavía. B6/B7 NOT_RUN.** Este texto no es un permiso, un testigo físico POST, ni autoriza un cambio de puntero. SQL16 ACTIVE, S1, stock real, pagos, Apply productivo, V2 productiva, Auto/Noche y G15 OFF.

## B1 — evidencia vigente, límite y problema preciso

1. Predecesor S0B1C2B certificado con B7 PASS DEV XML original **26/26** (14 PRE + 12 regresión C1), código `8085ff15e17d8e84a454393b17e791ef19bce502`, CI `46323053187` SUCCESS, guard código `46323053165` SUCCESS. Cierre durable `docs/v5/FARO_S4_W05_A3_A3A1C4J2S0B1C2B_B7_PASS_BORROWED_ROOT_PRE_XML26_20261129.md`; permiso consumido BLOCKED. No reabrir S0B1C2A/B, S0B1C0/C1, S0B1B ni los otros B7 certificados.
2. S0B1C2B demuestra PRE bajo root lease prestado, SQL15 elegido, J1 VALIDATED, INTENT, ticket V13 auténtico y cinco DB + Kitchen leídas. La capacidad `BorrowedOriginalIntentScopeDev` muere en `finally`; no sobrevive a pointer CAS. El propio S0B1C2B verifica ausencia de `FileActiveGenerationPointer.compareAndSet` y journal advance: NO demuestra el estado POST.
3. Contrato raíz `docs/v5/FARO_S4_W05_A3_A3A1C4J2S0B1C2_PHASE_AWARE_PRESWITCH_RECOVERY_B1_B5_20261129.md`, blob `2b17e4173bf0e56b84d81b37d5026ab280b581e3`: POST necesita identidad *full SQL16 pointer (generationId + sequence)* y prueba runtime auténtica, no el recibo preSwitch que exige SQL15 seleccionado.
4. Código revisado en HEAD: `FileActiveGenerationPointer.kt` blob `9b101a489819297ddf70406b990e5e5952de2a7b`; `GenerationSwitchCoordinator.kt` blob `d6819bf17b5d45a365908257a31b7e2fdd39006f`; `ValidatedGenerationActivation.kt` blob `b5d7e2f25875e4416ca09f26ed39dce4c999f01f`; `FaroV5Household16Evidence2DevJournaledCutover.kt` blob observado en HEAD. `ActiveGenerationPointer` conserva `sequence`, pero `ActiveGenerationPointerPort.compareAndSet` sólo admite `expectedGenerationId`; `GenerationSwitchCoordinator.recover` evalúa `pointerId` (sólo ID) para SWITCH_PREPARED/SWITCHED/HEALTH_VERIFIED y rollback. Por ello **no existe aún prueba durable de mismo ID con otra secuencia** en dichas rutas.
5. `ValidatedGenerationActivation` permite recuperar el crash entre pointer publish y journal advance; `SWITCH_PREPARED` puede coexistir con puntero ya SQL16. Además invoca `hostCanOpen` en distintas fases y permite rollback antes de admitir escrituras. Un booleano genérico o la autenticación PRE anterior no bastan como prueba POST.

## B2 — reutilización sin contaminar autoridad

- Conservar `MaintenanceOperationId`, `FileActiveGenerationPointer`, `FileBootstrapJournal`, `GenerationSwitchCoordinator`, `FileGenerationReplayFence`, `SingleProcessMaterialWriteGate`, C4J1 ticket/V13 auténtico, S0B0 INTENT, S0B1B recibo físico original, C1 lector ACTIVE-compatible cinco SQLite y seis secciones Kitchen.
- Reutilizar la prueba/fixture *original* del ticket SQL16 y su fuente SQL15 para trazar vínculo de operación; no reinterpretar esa evidencia PRE como testigo POST.
- Requerir **una sola** autoridad de root/lease y gate. No adquirir `finance9-dev-root.lock` anidado en el mismo proceso, ni derivar un grant de callbacks booleanos inventables.
- V4.4 sólo referencia UX; ningún código nuevo de V4.4. No tocar W1/W2/W3 ni S0A. Mantener Evidence separado de Reality y prohibir comandos de compra/consumo por planificación.

## B3 — alternativas, investigación externa y decisión

- **Descartar A: devolver POST=true a partir del receipt PRE/J1 VALIDATED**. Después del CAS, el receipt sigue atestiguando SQL15 seleccionado y es obsoleto por diseño.
- **Descartar B: tolerar full-pointer ABA mediante `generationId` solo**, ya que la secuencia del archivo activo cambia en cada CAS; reinicio/carrera podrían admitir otro estado.
- **Descartar C: reabrir root lock en POST dentro de C4J1**: Java NIO prohíbe locks solapados en la misma JVM (`OverlappingFileLockException`); el owner actual debe prestar o transferir una capacidad tipada sin duplicar lock.
- **Descartar D: modificar S1/start/recover como parte del testigo POST**: mezclaría observación con activación, replay fence y potencial modificación de Reality; rompe el alcance aislado S0.
- **Candidato E (requiere prueba):** `PostPointerRuntimeWitnessDev` efímero y de sólo lectura, asociado a operación/ticket original, origen full SQL15, destino full SQL16, fase del journal y mismo root lease; doble lectura del puntero y journal antes/después del runtime físico C1; rechazo de todos los estados ambiguos, con `materialWritesAccepted=false`. No persistir como grant de activación; ninguna llamada a CAS o transición de journal. Cuando la fixture de POST no pueda producirse sin una transición S1 real, STOP y separar un harness DEV aislado *en pruebas* con cambios auditables, jamás hacer CAS en código productivo de S0B1C2C.
- SQLite WAL: documentación primaria `https://www.sqlite.org/wal.html`, `https://www.sqlite.org/walformat.html` y `https://www.sqlite.org/isolation.html`. Un lector WAL observa su snapshot por transacción; no garantiza atomicidad entre cinco DB ni convierte un recibo PRE en POST. Licencia de las fuentes/documentación: consulta técnica, sin incorporar código de terceros.
- Java NIO: referencia primaria `https://docs.oracle.com/en/java/javase/11/docs/api/java.base/java/nio/channels/FileLock.html`; las regiones solapadas y el cierre de canales requieren atención, tampoco equivalen a locks reentrantes. No incorporar código Oracle.

## B4 — matriz de testigos y preparación pendiente de congelar

**Contrato candidato POST (sin READY):**
- `operationId` exacto; ticket original con hash y fuente SQL15 full pointer; tipo RESTORE y target SQL16; J1 y ledger sin sustituciones.
- `selectedTarget` completo de SQL16 con `sequence > origin.sequence` y `generationId == ticket.target`. No aceptar ID sin sequence, puntero leído sólo una vez ni pointer distinto en bordes.
- Fase `SWITCH_PREPARED` con destino elegido **sólo para investigar crash luego del CAS y antes del journal**, y `SWITCHED` / `HEALTH_VERIFIED` para runtime; cada fase requiere discriminante distinto, nunca autorizar promoción por mera coincidencia de generación.
- `materialWritesAccepted=false`, root lock vigente, gate en quiescence, host cerrado y foreground/owner válidos; readback físico de cinco SQLite y Kitchen; no WAL frames materiales, recibos/artefactos intactos; checks antes/después y cierre de conexiones.
- Retorno exclusivo `OBSERVED_POST_DEV_ONLY` o `STOP`. Sin `canOpenAsActive=true`, sin `ActivationResult.Activated`, sin INSERT, Apply, pointer CAS, journal CAS, rollback, replay fence ni publicación de recibo productivo.
- Probar fixture física positiva de POST con puntero SQL16 *y* estado exacto del journal, sin fabricar un comprobante lógico; fixture de crash entre puntero y journal; restart/retry; cambios ABA de sequence con ID estable; operación/ticket ajenos; dos locks; revocación de owner/foreground; cambios de gate; materialWritesAccepted=true; corruptela del recibo/DB/sidecars; fallos de conexión; cierre y expiración de scope; observación jamás muta puntero ni journal.

**Rutas candidatas a auditar antes de congelar:**
`v5/maintenance/src/main/kotlin/ar/com/faro/v5/maintenance/GenerationSwitchCoordinator.kt` (análisis de fase solamente; sin alterar aquí),
`v5/maintenance/src/main/kotlin/ar/com/faro/v5/maintenance/FileActiveGenerationPointer.kt`,
`v5/store/generation/src/main/kotlin/ar/com/faro/v5/generation/FaroV5Household16Evidence2DevJournaledCutover.kt`,
`v5/store/generation/src/main/kotlin/ar/com/faro/v5/generation/FaroV5GenerationStoreGraph.kt`,
test nuevo de POST y workflow dirigido. **No son rutas autorizadas ni congeladas.** Antes de READY definir exactamente qué componente es dueño del método de POST y cómo una fixture demuestra el punto post-CAS sin activar el flujo real.

## B5 — adversarial y disposición formal

Hallazgos bloqueantes actuales:
1. Interfaz de CAS y recuperación general usan `generationId` en vez de atestiguar siempre el puntero **completo**, mientras que el contrato POST exige sequence. S0B1C2C debe rechazar ABA incluso si S1 sigue sin rediseñar.
2. No está evidenciada fixture POST original que reproduzca el crash tras publicar puntero y antes de avanzar journal con el mismo operationId y ticket, sin abrir material writes.
3. No está congelada una interfaz del witness POST ni sus rutas funcionales exactas, por lo que un READY sería especulativo.
4. Ninguna CI/XML POST ha sido ejecutada; el PASS PRE 26/26 no se extiende a POST.

**B5 NO-GO / STOP para B6 y READY** hasta resolver y documentar estos tres riesgos de diseño con pruebas negativas y congelación de rutas, guard documental independiente y permiso exacto propio. Este documento sólo adelanta el análisis B1–B5 de la siguiente unidad; no sustituye una preauditoría revalidada al HEAD vivo, ni el B7 posterior. Writer debe liberarse tras checkpoint. S0B1C2 global y W05-A3 siguen OPEN; SQL16 ACTIVE/S1/V2 productiva/stock real/pagos/Auto/Noche OFF.
