# FARO V5 — W05-A3 B3C2: clasificación diagnóstica PRE/POST y recovery, B1–B5 diferencial

Fecha Argentina 2026-11-30 / CI UTC 2026-12-01. Repositorio `etacsantafe-source/FARO-V5`, rama `work/s3-night-20261102`, HEAD auditado `e4b1890d586aadf70c335a57bebf71dcb3bc9447`. Unidad `S4_W05_A3A1C4J2S1B1D2B0B3C2_OWNER_PHASE_RECOVERY_DIAG_DEV`.

**B5 CONDICIONAL GO para adapter de solo diagnóstico en `store/generation` y pruebas JVM.** NO-GO para otorgar testigos reales PRE/POST, D2B1/C4J1, CAS, SQL16 ACTIVE, rollback, Apply, Android/G15, V2 productiva y todo writer nuevo. No hay READY ni B6 en este documento.

## B1 — evidencia y hueco exacto contra HEAD

- B3C1 terminó B7 scoped Linux/JDK21: código `326f373644ce893f53e22e4738eae38da7f0a355`, documento `FARO_S4_W05_A3_B3C1_OWNER_BOUND_ORIGINAL_REPLAY_FENCE_B7_PASS_XML65_20261130.md` blob `58e6ccb729780f1461edcfc707e2b54998b2244a`, 12 nuevos + 53 regresión originales = 65/65, CI `46561436714` SUCCESS, guard final `46561929931` SUCCESS. HEAD presente `e4b1890d586aadf70c335a57bebf71dcb3bc9447`, writer RELEASED epoch2554, permiso BLOCKED consumido. No repetir B3C1.
- `FileSql16DevRootLeaseOwner.kt` blob `d5cb1e0920e21b60d7e32ab8e56a25f01768fada`: `observeOriginalOperationPointerPhaseFenceDevOnly(operationId)` lee J1 ticket+INTENT y journal último + puntero FULL N o N+1 + fence original `ABSENT`/`PRESENT_MATCHING` bajo el MISMO owner/granular gate. Rechaza conflictos y revocación; DTO efímero sin autoridad. El FileLock sigue advisory, `closedDevHost` cooperativo y dos lecturas NO prueban snapshot atómico ante otros escritores.
- Políticas puras de `store/generation`: `Sql16PreSwitchPhasePolicyDev.kt` blob `b582e3b01dada1ae16647546d17965c31a773fba` (**16/16 JVM PASS históricos**) y `Sql16FullPointerRecoveryPolicyDev.kt` blob `91cd59ffdde832cac805a48fc77b8a13a79ba54c` (**40/40 JVM PASS históricos**). Reciben `BootstrapJournalEntry`, operación, origin FULL, target, selected FULL, Boolean fence, y devuelven solo decisiones que exigen testigo adicional, STOP o no-rollback. Ninguna muta ni concede admisión.
- `v5/store/generation/build.gradle.kts` blob `50ca3806b25e3b323a2c093fdff67e5be54743db` ya declara `implementation(project(":maintenance"))`; **NO hay dependencia inversa**. Adaptar en `generation`, nunca importar política `generation` desde `maintenance`.
- Límite comprobado: B3C0/B3C1 owner solo admite `origin N` y `target N+1`. Política recovery contempla `rollback origin N+2`. B3C2 no debe fabricar un snapshot owner N+2 ni anunciar cierre de rollback: devolver STOP para un DTO sintético N+2, dejar ese escenario a D2B2/S1B2 con contrato y permisos separados.
- `FaroV5Household16Evidence2DevJournaledCutover.kt` sigue con FileChannel/FileLock independiente + constructors legacy con mkdir; no migrado. Las fases VALIDATED/SWITCH_PREPARED/SWITCHED de política NO son pruebas de C4J1 real ni autoridad PRE/POST.

## B2 — V4.4, reutilización, regresión mínima

V4.4 solo referencia UX de Cocina; NO tiene estos contratos durables de root/SQL16. Reutilizar exactamente los dos objetos de políticas existentes, `BootstrapJournalEntry`, el DTO público pero **forjable** de observación B3C1 y el método real de owner. No duplicar políticas, no agregar FileLock ni abrir otro owner. Reutilizar tests S0B1C2A 16/16 y S1A 40/40 solo como REGRESIÓN AFECTADA por el nuevo adapter; no reescribir casos ni invocar B7 de otras unidades. Sin modificar `maintenance`, políticas originales, C4J1, SQLite, pointer, replay-fence o Android.

## B3 — alternativas y decisión

A. Resolver fases dentro de `maintenance` importando `generation`: **DESCARTADA**, dependencia cíclica.
B. Copiar reglas a una tabla en owner o crear Boolean `canOpen`/`canApply`: **DESCARTADA**, divergencia y falsa autoridad.
C. Aceptar `replayFenceInstalled=false` sin lectura o aceptar un objeto DTO ajeno como autenticación durable: **DESCARTADA**.
D. **ELEGIDA:** objeto `internal Sql16OwnerBoundPhaseDiagnosticDev` en `generation` con `observeAndClassifyDevOnly(owner,operation)` que llama una sola vez al método original owner-bound B3C1, y función pura `classifyObservedDevOnly(snapshot)` para análisis/test sintético. Construye temporalmente `BootstrapJournalEntry(RESTORE, origin.generationId,target,phase,accepted)`, valida journalSequence positiva, ticket hash SHA256 hexadecimal, IDs distintos, selected exactamente origin N o target N+1, origen `sequence <= Long.MAX_VALUE-2`, y pasa el Boolean únicamente de `ABSENT` o `PRESENT_MATCHING` REAL observado a ambas políticas originales. La función no conserva estado ni credencial; para snapshots malformados devuelve ambas decisiones STOP.
E. Pretender que un resultado `PRE_WITNESS_REQUIRED` significa testigo emitido, que `POST_WITNESS_REQUIRED` es runtime verificado o que `NO_ROLLBACK` implica rollback ejecutado: **DESCARTADA**. Diagnóstico exclusivamente.

## B4 — contrato API, scopes exactos, pruebas

**Tres rutas B6 propuestas (SOLO si guard documental SUCCESS, READY exact3 independiente y guard READY SUCCESS):**

1. `v5/store/generation/src/main/kotlin/ar/com/faro/v5/generation/Sql16OwnerBoundPhaseDiagnosticDev.kt`: adapter `internal` de datos, llamada al owner vigente y clasificación pura. DTO `DiagnosticOnly(preSwitch,recovery)` sin permisos. No filesystem ni SQL en generation.
2. `v5/store/generation/src/test/kotlin/ar/com/faro/v5/generation/Sql16OwnerBoundPhaseDiagnosticDevTest.kt`: **20** tests nuevos de adaptador sobre DTO sintético forjable (no reclamar raíz física): `VALIDATED` PRE, SWITCH_PREPARED antes/después pointer, SWITCHED/HEALTH target, HEALTH fenced antes y después accepted, COMPLETED accepted fenced, fences prematuros/conflictivos, accepted sin fence, rollback target diagnóstico sin permiso, rollback N+2 bloqueado, foreign target, sequence cero, near-overflow. Fijar cada salida de ambas políticas para casos reales y STOP adversariales. Los 56 tests originales de política permanecen sin tocar.
3. `.github/workflows/faro-v5-s4-w05-a3-b3c2-owner-phase-diagnostic.yml`: Linux/JDK21 DEV, unidad `S4_W05_A3A1C4J2S1B1D2B0B3C2_OWNER_PHASE_RECOVERY_DIAG_DEV` en job.if, preflight parent READY exact3 + `faro-protocol-gate`, Gradle `:store:generation:test` dirigido a tres suites, XML originales **20+16+40=76/76**, artifacts incluso en fallo. Los workflows históricos de las políticas no deben dispararse (rutas intactas). SDK Android del entorno Actions sigue la preparación de workflows S1A/S0B1C2A; no tocar el teléfono.

**Contrato de seguridad:** solo clasificación en memoria de datos previamente observados por owner. `classifyObservedDevOnly` acepta DTO sintético para tests y es forjable; ningún usuario debe interpretar clasificación de un DTO proporcionado externamente como autenticación. Aun en el camino owner, lock y gate son cooperativos; no hay snapshot atómico, autorización de opening, cambio de fase ni de puntero.

## B5 — matriz adversarial y STOP

- Malformado `journalSequence<=0`, ticket hash no canónico, origin/target iguales, sequence N+2 o `Long.MAX_VALUE-1`, accepted en fase pre-switch: devolver `STOP/STOP`, no throw que se confunda con permiso.
- Fases + puntero exacto: `VALIDATED/SWITCH_PREPARED` N + fence ausente → PRE requerido; `SWITCH_PREPARED/SWITCHED/HEALTH_VERIFIED` N+1 + fence ausente → POST requerido; `HEALTH_VERIFIED` N+1 + fence presente accepted=false → RECHECK; accepted=true → NO_ROLLBACK. `COMPLETED` accepted=true fence=true → NO_ROLLBACK. Todo es **nombre de decisión**, jamás admisión real.
- Fence presente antes de switch o accepted sin fence → STOP. ROLLBACK_PREPARED en N+1 puede producir decisión `ROLLBACK_TARGET_REQUIRES_NEW_WITNESS` diagnóstica; N+2 jamás emitido por el owner actual → STOP. Old root/write inestable se detecta/lanza en B3C1, no replicar tests aquí.
- **B5 GO condicional para un único adapter DEV en nuevas rutas.** STOP ante imports circulares, cambio de políticas/maintenance, rutas > exact3, falso permiso de activación o cualquier CI roja. Mantener B7 RED_FIX si falla antes de otro código funcional.
- **B5 GLOBAL NO-GO:** no hay C4J1 migrado, root descriptor verificable contra adversarios, CAS puntero FULL cinco rutas, crash-safe Recovery/Undo ni admisión SQLite WAL de cinco DB. V2 productiva, pagos, Apply, stock real y Auto/Noche OFF. `main` y V4.4 intactos.

Cadena obligatoria: publicar doc → guard SUCCESS → publicar READY por CAS writer → guard READY SUCCESS → B6 exact3 → CI original XML76 + guard → B7 documentado, permiso BLOCKED, writer RELEASED y guard final. **Ningún B7 previo se repite como nueva acreditación.**
