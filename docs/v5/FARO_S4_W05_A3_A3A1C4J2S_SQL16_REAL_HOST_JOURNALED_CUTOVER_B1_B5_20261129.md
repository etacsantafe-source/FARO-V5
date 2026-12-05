# FARO V5 — W05-A3A1C4J2S · preauditoría B1–B5 de host SQL16 real + corte journaled / recuperación

Fecha local: 2026-11-29. Repositorio `etacsantafe-source/FARO-V5`; rama `work/s3-night-20261102`.
**BASE VERIFICADA:** `7d5ef064f4e1c6539885c29e64bbdd6ecd7bb84b`.
**SOLO DOCUMENTACIÓN DE ANÁLISIS**: B6 NOT_RUN, B7 NOT_RUN, **NO READY**, SQL16 sigue sin ACTIVE, sin switch, sin operación económica real. Esta preauditoría no hereda el permiso BLOCKED de C4J2R.

## B1 — evidencia real y brecha verificable

1. C4J2R cerrada B7 scoped DEV: código `6ce4b8f2ef9a66535ae22f18e235808494ade38d`, CI dirigida `46259822160` COMPLETED SUCCESS y XML JUnit original **5/5, 0 fallos, 0 errores, 0 skipped** (artefacto `15310005527`); guard de código `46259821986` SUCCESS, cierre y puntero `7d5ef064f4e1c6539885c29e64bbdd6ecd7bb84b`, guard final `46260185819` SUCCESS, writer RELEASED epoch2354. Documento `docs/v5/FARO_S4_W05_A3_A3A1C4J2R_B7_PASS_WAL_READINESS_XML5_20261129.md` blob `a9f91af53a227023f0631c7dc8137997fb34a177`. R prueba inspección WAL-aware de un **snapshot temporal privado** de los cinco stores del stage SQL16 SEALED bajo root lease, no host SQL16 seleccionado ni autoridad para CAS.
2. C4J1 código `2b4fef300e3d1c292d50316c9bfc2c6d5584cc57`, CI `46213754188` 8/8 PASS: ticket original SQL16, journal RESTORE `PREPARING→STAGED→VALIDATED` y puntero SQL15 intacto. `FaroV5Household16Evidence2DevJournaledCutover.kt` tiene `authorize/inspectPrepared`, **no** `start/recover` activadores; su ticket vincula SQL15 COMPLETED al V13 auténtico y al target SEALED. `FaroV5Household15Evidence2DevJournaledCutover.attestCompletedPredecessorForSuccessor` aporta el testigo correcto con pending del sucesor; **no** volver a certificar C4J0/J1.
3. C4P CI `46210262254` 2/2 PASS garantiza genealogía COMMITTED real compra/recepción→SQL15→archivo V13 original→SQL16 STAGED. C3B2 CI `46207786723` 9/9 readback original V13; no inventar un segundo Apply.
4. `FaroV5GenerationStoreGraph.kt` blob actual `7cdc8963b90984ab155dfef0e2417e42db87dbeb`: `requireStrictV2StoreSchemas` **prohíbe** `householdStage16 && activeGeneration`; `inspectSql16CandidateReadinessDevReadOnly` exige SQL15 seleccionado y consulta el scratch, nunca un SQL16 host después del switch.
5. `RealityStore.kt` blob `601239cfc80e73de1f7220cd3a734bbd47d602c2`: tiene `householdStage16ReadOnly` con `immutable=1` exclusivo SEALED; el ejemplo ACTIVE tipado actual es `householdActive15DevReadOnly` (con WAL/ACL/gate). **No existe `householdActive16DevReadOnly`**. Un reader SQL16 ACTIVE no puede simularse con el stage reader.
6. `ValidatedGenerationActivation.kt` blob `b5d7e2f25875e4416ca09f26ed39dce4c999f01f`: `GenerationPreSwitchAdmissionPort.canOpenAsActive` debe abrir realmente el destino ANTES de pointer CAS, luego el coordinador verifica runtime, replay fence, journals y rollback si `materialWritesAccepted=false`. Un callback `true` es certificación falsa. `FaroV5Household15Evidence2DevJournaledCutover.kt` blob `4a96313f7c4e49514d2e68bc025abc41e77d42e0` muestra `start/recover` y fases históricas; conservarlo cerrado, sólo comparación.
7. Brecha específica observada en CI original de R `46258811666`: abrir con SQLite READONLY *en el SQL16 SEALED original* creó metadatos `-wal/-shm` y rompió la prohibición de sidecars del stage (4/5). R lo resolvió leyendo sobre scratch privado y preservando origen. **Ese scratch no prueba que abrir el target físico pre-switch y luego seleccionado preserve el ticket/semántica**. Esta discrepancia es una puerta arquitectónica real, no un simple permiso faltante.

## B2 — comparación V4.4 / V5, reutilización sin repetir

- V4.4 solo sirve como referencia UX Cocina; no portar bases de datos ni su motor. Conservar cinco stores (Workspace, Reality, Auxiliary, Commercial Evidence, Web Evidence), Evidence≠Reality, material gate, single writer CAS, LOCAL_ONLY y full pointer (generationId+sequence).
- Reutilizar ticket J1 intacto, `FileBootstrapJournal`, `FileGenerationReplayFence`, `GenerationSwitchCoordinator`, `ValidatedGenerationActivationCoordinator`, `ActiveSqlitePreflight`, FBS2v13 original y prueba de Kitchen de seis secciones. No duplicar el histórico SQL15 `start/recover` sin reauditar invariantes de SQL16.
- Distinguir explícitamente (a) sealed stage inmutable para archivo V13, (b) admisión real del mismo target físico pre-switch con WAL, (c) seleccionado SQL16 ACTIVE con read-only host y (d) coordinación de rollback. R sólo certifica (a) más inspección de copia privada; no (b)–(d).

## B3 — investigación técnica y decisión

Fuentes primarias: SQLite `https://www.sqlite.org/wal.html` (abrir WAL READONLY puede requerir `-shm/-wal` preexistentes o permiso de crearlos; no atomicidad multi-DB), `https://www.sqlite.org/uri.html` (`immutable=1` desactiva locks/detección y no sirve para ACTIVE mutable), `https://www.sqlite.org/walformat.html` (reglas sidecar y cleanup). La prueba real de R corrobora creación de sidecars del driver actual.

- A: aceptar R scratch como `GenerationPreSwitchAdmissionPort` y devolver `true` — **DESCARTAR**: no abre target físico ni comprueba host seleccionado.
- B: abrir el original `householdStage16ReadOnly` con `immutable=1` tras switch, o ignorar el WAL — **DESCARTAR**: silenciosamente puede leer una versión obsoleta.
- C: abrir directamente el target original SEALED antes de CAS e ignorar/quitar `-wal/-shm` — **DESCARTAR**: rompen invariantes de stage, fingerprint/ticket y race; borrar sidecars vivas es peligroso.
- D: dividir C4J2S en **S0** (resolver/validar rigurosamente transición física del stage SEALED a pre-switch WAL-aware real con lease, journal y admisión tipada; preservar prueba de ticket) y **S1** (hacer `start/recover/rollback` con el coordinator solo después de S0 B7 y permiso propio) — **ADAPTAR sujeto a prueba adversarial**. Separar S0 y S1 evita habilitar un switch basándose en evidencia de scratch.
- E: copiar los cinco archivos mientras siguen en uso como si fuera un backup atómico multi-DB — **DESCARTAR**: no hay transacción global entre WAL de varios archivos.

**Decisión B3:** hacer diseño y prueba de factibilidad S0 primero. Si no se puede autenticar el stage original y luego abrir el target físico pre-switch sin perder los anclajes del ticket durable, **NO-GO / REDESIGN**, no inventar garantía. Aun con S0 PASS, S1 exige su preauditoría, READY y CI independientes.

## B4 — contratos candidatos, límites y rutas aún NO READY

**C4J2S0, candidato de factibilidad de host físico SQL16 read-only pre-switch (sin CAS):**
- `v5/store/reality/src/main/kotlin/ar/com/faro/v5/store/reality/RealityStore.kt`: fuente eventual de admisión exclusiva SQL16 candidata WAL-aware/read-only, ACL y gate explícitos, manteniendo `householdStage16ReadOnly` SEALED separado. Nunca reutilizar el boolean stage como ACTIVE.
- `v5/store/generation/src/main/kotlin/ar/com/faro/v5/generation/FaroV5GenerationStoreGraph.kt`: puerta real de selección candidata bajo root lease, pin SQL15, ticket J1 y fingerprint, no `activeGeneration=true` permisivo ni owner de stock/Cocina.
- `v5/store/generation/src/test/kotlin/ar/com/faro/v5/generation/FaroV5Household16RealPreSwitchHostTest.kt` NUEVO: pruebas del archivo canónico real, sin shadow copy como única prueba, stage/ticket íntegros antes/después, relock, WAL y sidecars, ABA, host falso y apertura/reapertura; nunca cambia puntero.
- `.github/workflows/faro-v5-s4-w05-a3a1c4j2s0-real-preswitch-host.yml` NUEVO: JVM dirigido + XML original y guard, HEAD/permiso exactos.
- **Dependency gate antes de congelar exact4**: determinar si hace falta un cambio documental/protocolado del journal/ticket para estado `PRE_SWITCH_READY`; si sí, agregar `FaroV5Household16Evidence2DevJournaledCutover.kt` y reauditar la huella de destino, jamás agregar ruta después de emitir READY. S0 no tiene READY y B6 NOT_RUN.

**C4J2S1, futuro cutover/recovery solo tras S0 B7:**
- Candidatas `FaroV5Household16Evidence2DevJournaledCutover.kt` + `FaroV5GenerationStoreGraph.kt` + `RealityStore.kt` + nuevo test `FaroV5Household16JournaledSelectionRecoveryTest.kt` + workflow propio. Congelar rutas y permisos **después de S0**; no mezclar B6 S0/S1 ni crear stock writer.
- Contrato: `start` requiere foreground genuino, ticket J1 original y prior SQL15 COMPLETED, journal VALIDATED y host físico preSwitch certificado. `recover` idempotente tolera crash por fase; rollback seguro antes de aceptar material writes; revalidar source/target/pointer (incluida sequence), archivo V13 y sesiones, replay fence, cinco DB, seis secciones Kitchen, y no permitir Apply. Nunca asumir que `SQL16 ACTIVE` equivale a SQL16 productiva.

**El presente documento NO emite READY para S0 ni S1**, no habilita escribir `v5/**` y no cambia `FARO_PROTOCOL_WORK_PERMIT.json` (sigue BLOCKED tras R).

## B5 — matriz adversarial y condiciones STOP

- S00: origen SQL15 real COMPLETED y exact full pointer; J1 ticket SQL16 VALIDATED, target stage original V13 y digest de cinco stores; faltar cualquiera → STOP sin side effects.
- S01: prueba real target físico pre-switch WAL-aware en lease exclusivo, sin usar `immutable=1`, mismo fingerprint/semántica de J1 y recuperación de sidecars reales; ningún cambio del puntero SQL15; si no se logra un perfil durable seguro, STOP/S0 NO-GO, no usar scratch como prueba sustituta.
- S02: root ocupado/revocación, symlink/hardlink en store/sidecar/ticket, archivo parcial, WAL corrupto o frame no admitido, stage swap, fingerprint ABA, foreign ticket/journal, sequence ABA, foreground expirado → BLOCKED sin CAS.
- S03: una vez certificado S0, S1 cubre crash después de `PREPARING`, `STAGED`, `VALIDATED`, `SWITCH_PREPARED`, `SWITCHED`, `HEALTH_VERIFIED`, `COMPLETED`; ningún doble Apply ni segundo ticket o journal. Rollback solo antes de materialWritesAccepted y con reader SQL15 real; fallo post-commit exige recuperación sin rollback oculto.
- S04: `GenerationPreSwitchAdmissionPort` nunca devuelve `true` de stub; post-switch runtime SQL16 incluye cinco schemas exactos, 6 Kitchen y ACL; SQL15 legacy rechaza SQL16, SQL16 reader no adquiere permisos de escribir ni pagos.
- S05: CI exacta SHA por unidad, evidencia JUnit XML original, guard SUCCESS, writer CAS liberado entre commits y no retenido durante CI. Android API35/APK/G15 NOT_RUN hasta campaña posterior autorizada.
- S06: main, V4.4, S2, W1/W2/W3/A1/A2 y unidades certificadas intactas. V2 productiva, pagos, stock real y Auto/Noche OFF.

**Salida B1–B5:** delta documental S0/S1 identificado; diseño S0 requiere demostrar consistencia física WAL/sidecar + ticket antes de marcar rutas exactas y emitir READY. No se certifica corte ni activación SQL16. Próximo avance seguro: auditoría técnica específica de S0 con código exacto, contrato durable o NO-GO, y guard documental independiente.
