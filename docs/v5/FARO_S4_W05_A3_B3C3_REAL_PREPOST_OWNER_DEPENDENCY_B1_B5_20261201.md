# FARO V5 — S4 W05-A3 B3C3 · PRE/POST real y owner C4J1 (B1–B5 diferencial)

Argentina 2026-12-01. Rama `work/s3-night-20261102`. Baseline `6931d8c62a44ea69cbfd910be4bfc6c581e9e768`.
Unidad documental: `S4_W05_A3A1C4J2S1B1D2B0B3C3_REAL_PREPOST_OWNER_DEPENDENCY_AUDIT`.

**B5 NO-GO funcional: no READY, no B6/B7, no SQL16 ACTIVE.** No se reabren unidades certificadas.

## B1 — evidencia contra código y CI reales

- B3C2 documentado B7 PASS en `FARO_S4_W05_A3_B3C2_OWNER_PHASE_RECOVERY_DIAG_B7_PASS_XML76_20261130.md` blob `a92b9de07f9bb6d6040f687fd0e3ff112f71af16`. Código `04f51875a123eaf9977f12e0f773013e35a6f346`; guard `46563093372` SUCCESS; CI `46563093380` SUCCESS, 20 pruebas nuevas + 56 regresiones originales (XML76/76). La CI amplia V2 `46563093286`, antes in_progress, fue observada ahora completed SUCCESS. No repetir ni confundir esa CI general con XML76.
- `FileSql16DevRootLeaseOwner.kt` blob `d5cb1e0920e21b60d7e32ab8e56a25f01768fada`: único owner DEV con lock/gate y `acquireExistingReadTreeDevOnly` sin CREATE; observa J1/INTENT original, fase journal, pointer FULL N/N+1 y fence ABSENT/PRESENT_MATCHING. No autentica host frente a procesos no cooperativos ni autoriza CAS o PRE/POST.
- `Sql16OwnerBoundPhaseDiagnosticDev.kt` blob `8d60fec73e3bad567b41f4da2545aec91edd8fa8` reusa los originales `Sql16PreSwitchPhasePolicyDev` y `Sql16FullPointerRecoveryPolicyDev`. Su resultado es diagnóstico calculado a partir de DTO forjable, jamás testigo de ejecución.
- `FaroV5Household16Evidence2DevJournaledCutover.kt` blob `54a708b51616d2744ae121b65c0e563da8b7e74d`: `acquire` todavía abre su propio FileChannel/FileLock con CREATE, `requireLive` verifica ese lease. PRE invoca `FileSql16WalIntentLedger.observeCanonicalWithBorrowedRootLeaseDevOnly` entregando canal y lock crudos; POST realiza lectura SQL16 con ese mismo owner legacy. Métodos y pruebas previos son DEV VALIDATED/observación, no switch.
- `FileSql16WalIntentLedger.kt`: el borrowed reader acepta un par FileChannel/FileLock de terceros y comprueba colisión del root lock en JVM, no identidad del par con root; el collage fue demostrado en S1B1D1. Sus constructores `DurableRecordDirectory` y `FileGenerationReplayFence(root)` pueden crear directorios, lo que es incompatible con el lector sin CREATE. D2B0 aún no aporta a C4J1 una observación WAL de cinco stores bajo owner nuevo sin préstamo crudo.
- Dependencia formal previa D2B: `FARO_S4_W05_A3_A3A1C4J2S1B1D2B_C4J1_OWNER_MIGRATION_B1_B5_20261130.md`, blob `9488020394141cef1b5c109b76f644995d91f254`, D2B0 lector → D2B1 migración → D2B2 host/crash. Siguen sin B7 para el enlace funcional.

## B2 — reuso sin contaminar

V4.4 solo aporta UX, no owner/CAS SQL16. Conservar `:store:generation -> :maintenance`, root owner único, material gate, J1/INTENT/phase originales, fuentes V13 y cinco DB, políticas puras y tests C4J1/PRE/POST/WAL previos. Nunca invertir dependencias ni repetir B3C0 XML42, B3C1 XML65, B3C2 XML76, D2A y D1.

## B3 — alternativas y elección

A. Convertir diagnosis B3C2 en token persistente: **DESCARTAR** por DTO forjable, obsolescencia y ausencia de testigo real.
B. Reutilizar el borrowed lease crudo como credencial de nuevo owner o abrir otro FileLock: **DESCARTAR** por collage, doble titularidad y no reentrancia JVM.
C. Mezclar migración C4J1, switch, CAS FULL, rollback y Android: **DESCARTAR**, S1B2/S1C y crash sin certificar.
D. **CANDIDATO:** puente Maintenance de lectura WAL/INTENT sin CREATE, ligado al objeto FileSql16DevRootLeaseOwner vivo, operacion/target/origen FULL, resultado efímero, sin exportar canal, lock, Boolean ni mutación arbitraria. Solo tras B7 propio pasar a D2B1 migración C4J1 a exactamente un owner. Seguir con legacy DEV aislado hasta entonces.

## B4 — contrato de siguiente ejecución

1. **D2B0 WAL-owner PRE bridge, B1–B5 específica:** fijar API de tipo cerrado para las cinco bases/INTENT original bajo el mismo owner y comprobar que ningún constructor de observación hace mkdir. Rechazar colisión de root, alias symlink/hardlink, lease cerrado/revocado, host abierto, cambio de fase/journal, fence ajeno, op/target falso, seq ABA, archivo incompleto, devolución de scope expirado y doble lock. Sin callback genérico de escritura. Definir rutas exactas test/CI y gradle; guard documental y READY individual antes de B6.
2. **D2B1 C4J1:** sustituir adquisición/cierre del lock legacy por el owner Maintenance; PRE llama al nuevo puente bajo lease original y POST al revalidador runtime con scope nuevo, sin persistir PRE/POST ni publicar pointer. Conservar firma host actual y `VALIDATED_ONLY` hasta otra unidad independiente. Auditar cierre por error/crash y tests afectados originales, no rerun por inercia.
3. **D2B2 y siguientes:** identidad host no forjable y carrera path/descriptor, crash; luego S1B2 cinco writers CAS ID-only, S1C fases, S1D/S1E recuperación y Android. No habilitar SQL16 ACTIVE ni Apply durante estos pasos.

## B5 — adversarial y fallo cerrado

**NO-GO para código B3C3 o READY funcional.** Aún no hay bridge WAL bajo único owner, C4J1 conserva lock crudo, callback closedDevHost es cooperativo, FileLock advisory y fileKey del Path no equivalen a prueba de descriptor bajo adversario; las dobles lecturas no forman snapshot atómico; los 5 CAS ID-only y ATOMIC_MOVE con reemplazo permanecen sin contrato durable no-replace; N+2 rollback no puede observarse con B3C1; no hay CI Android/G15 físico para esa unión.

**Resultado de este documento:** B1–B5 diferencial registrado, SIN nueva prueba, SIN B6/B7, SIN READY. Próximo D2B0 lector WAL owner-bound B1–B5 y después D2B1 C4J1. V2 productiva, SQL16 ACTIVE, pagos, stock real, Apply, Auto/Noche OFF. `main`, V4.4 intactos.
