# FARO V5 — W05-A3A1C4J2S0B1C · B1–B5 de admisión previa y recuperación SQL16 (DEV)

Fecha local: 2026-11-29. Rama `work/s3-night-20261102`.
Base de observación: `aa7feea07948f14b201c8025ff5551f93e8f25de`.
Unidad de preauditoría: `S4_W05_A3A1C4J2S0B1C_SQL16_PRESWITCH_ADMISSION_RECOVERY_DEV`.
**Estado: DOCUMENTACIÓN B1–B5 preparada; B6 NOT_RUN; B7 NOT_RUN; NO READY.**
No activar SQL16 ACTIVE, pointer CAS, rollback, stock, pagos, V2 productiva ni Auto/Noche.

## B1 — Evidencia exacta y brecha nueva
- S0B1B B7 PASS acotado: código `36e4daa212d4f3b8a0ef19de15ccada17d8171ba`, CI `46295408942` SUCCESS, 14/14 JUnit XML originales (artifact `15324485441`), guard código `46295408871` SUCCESS y guard final `46295922385` SUCCESS sobre checkpoint `aa7feea07948f14b201c8025ff5551f93e8f25de`. Archivo B7 `docs/v5/FARO_S4_W05_A3_A3A1C4J2S0B1B_DURABLE_PHYSICAL_VERIFIED_B7_PASS_XML14_20261129.md` (blob `ebca66204d85bf9f7bd3b8419aeb7ae87cedea64`). Writer remoto RELEASED epoch2378; permiso previo BLOCKED/consumido. NO repetir S0A, S0B0, S0B1A o S0B1B.
- `FaroV5GenerationStoreGraph.kt` blob `9355371613a097b5d2693445aed525417d3f24cd`: `verifySql16CanonicalPhysicalDevOnly` hace cinco lecturas canónicas auténticas bajo `FileSql16WalIntentLedger.observeCanonicalUnderIntent`, valida Kitchen y recién entonces publica recibo. `inspectSql16CanonicalPhysicalReceiptDevOnly` es inspección durable sin abrir SQLite. Ninguno es un `GenerationPreSwitchAdmissionPort`.
- `FileSql16WalPhysicalVerificationReceiptDev.kt` blob `3e2c6c8e4732228ea1b8a43c8c2cf03231a96ff9`: único estado `PHYSICAL_VERIFIED_DEV_ONLY`, vinculado a operación, puntero completo SQL15, J1, INTENT y hashes de cinco DB. No concede token de activación ni prueba lector SQL16 seleccionado.
- `FaroV5Household16Evidence2DevJournaledCutover.kt` blob `dc76380e38ec8d779a265bcf57ca2f5d5234e286`: ofrece `authorize/inspectPrepared` para RESTORE VALIDATED; todavía **no** `start/recover` de SQL16. `FileSql16WalIntentLedger.kt` blob `ee95c0de1b3e04ae196153a358598d752bc46df0` exige journal VALIDATED, SQL15 COMPLETED, puntero full y replay fence ausente.
- `ValidatedGenerationActivation.kt` blob `b5d7e2f25875e4416ca09f26ed39dce4c999f01f`: `GenerationPreSwitchAdmissionPort.canOpenAsActive(kind,targetId)` se usa ANTES de `SWITCH_PREPARED` y de nuevo en recovery / `HEALTH_VERIFIED`; no lleva por sí solo operationId ni secuencia del puntero. `GenerationSwitchCoordinator.kt` blob `d6819bf17b5d45a365908257a31b7e2fdd39006f` recupera `SWITCH_PREPARED` distinguiendo anterior/target; algunas ramas se basan en ID de generación, no en una identidad de recibo.
- Brecha concreta: un booleano `true` o un recibo reutilizado de otra operación puede autorizar una selección sin apertura ACTIVE de los mismos cinco archivos y sin pin de root lease, original ticket/J1, apuntador completo, journal y preflight real. La ventana entre chequeo, publicación CAS y recuperación debe probarse, no suponerse.

## B2 — Reutilización / compatibilidad
- Reutilizar estrictamente J1, predecessor SQL15 COMPLETED, recibo S0B1B inmutable, INTENT S0B0, `FileActiveGenerationPointer`, `FileBootstrapJournal`, `GenerationSwitchCoordinator`, `ValidatedGenerationActivationCoordinator`, `FileGenerationReplayFence` y validación de las cinco bases, schemas y seis secciones Kitchen.
- V4.4 sólo orienta UX; no portar código de almacenamiento o cutover. Mantener Evidence separado de Reality y writer global, gate material, offline/local-only, idempotencia/Undo; W1/W2/W3 y A1/A2 cerradas no se reabren.
- SQL16 SEALED y su recibo no son equivalentes a SQL16 ACTIVE. El reader ACTIVE16 todavía requiere contrato propio; no usar `immutable=1`, el stage reader ni SQL15 ACTIVE como sustitutos.

## B3 — Investigación de alternativas, decisión
Fuentes primarias: `https://www.sqlite.org/wal.html`, `https://www.sqlite.org/walformat.html`, `https://www.sqlite.org/lang_attach.html`. Un lector WAL READONLY puede exigir/crear sidecars; los bytes `-shm` son transitorios y no deben autenticarse como un DB main. En modo WAL no hay commit atómico conjunto de múltiples bases.
- (A) Retornar `true` al puerto sólo porque existe `PHYSICAL_VERIFIED_DEV_ONLY`: **DESCARTAR**; evidencia de lectura pasada, no apertura ACTIVE ni lease presente.
- (B) Retornar `true` por `GenerationStoreGraph.openValidatedHousehold16ArchiveStage` o `immutable=1`: **DESCARTAR**; semántica SEALED, no ACTIVE real.
- (C) Hacer `start/recover` SQL16 y switch en la misma unidad de admisión: **DESCARTAR**; mezcla permisos B6/B7 y haría irreversible un gap sin prueba.
- (D) Introducir un puerto tipado exclusivamente DEV para admisión pre-switch, ligado al mismo `operationId`, target y puntero completo, que sólo afirme readback físico fresco si el host ACTIVE16 fue abierto/cerrado de manera genuina bajo lease y gate, sin CAS: **ADAPTAR CONDICIONAL / NO-GO hasta fixture original**.
- (E) Una unidad posterior separada para `start/recover/rollback`, runtime ACTIVE16, prueba de crash por fase y CAS real: **POSTERGAR a S1 con B1–B5 y READY propios**. No inferirlo de S0B1C.

## B4 — Diseño acotado, sin cerrar rutas todavía
- Objetivo S0B1C: demostrar el contrato del futuro `preSwitchAdmissionPort` por **simulación estricta sin cambiar puntero**, y documentar el puente entre recibo físico y admissibilidad ACTIVE. La interfaz booleana genérica no identifica operación: la instancia/adaptador deberá fijar (root real, operación, kind=RESTORE, SQL15 puntero **generationId+sequence**, SQL16 target, J1, INTENT y recibo), rechazar llamadas fuera de la identidad o fuera del lease; no servir como permiso global para cualquier target.
- Secuencia de candidato: root exclusive lease + material gate quiescent + foreground autorizado; revalidar J1/INTENT/recibo y hashes originales + predecessor SQL15 COMPLETED y pending journal exacto; instanciar lector ACTIVE16 WAL-aware read-only sobre los **cinco archivos canónicos** sin `immutable=1`; verificar schemas exactos, integrity/foreign keys, seis secciones Kitchen, ACL y cierre de conexiones; revalidar fence antes/después; devolver sólo admisión DEV informativa. Si no puede distinguir con garantías un lector ACTIVE16 de SEALED, STOP.
- Las rutas candidatas NO CONGELADAS para estudio del delta: `v5/store/generation/src/main/kotlin/ar/com/faro/v5/generation/FaroV5GenerationStoreGraph.kt`, `v5/store/reality/src/main/kotlin/ar/com/faro/v5/store/reality/RealityStore.kt`, `v5/store/generation/src/main/kotlin/ar/com/faro/v5/generation/FaroV5Household16Evidence2DevJournaledCutover.kt` (sólo si hace falta una fachada sin start), test **nuevo** `v5/store/generation/src/test/kotlin/ar/com/faro/v5/generation/FaroV5Household16PreSwitchAdmissionDryRunTest.kt` y workflow **nuevo** `.github/workflows/faro-v5-s4-w05-a3a1c4j2s0b1c-preswitch-dryrun.yml`. Revisar dependencia del coordinador en maintenance antes de congelar exactN. **Ninguna ruta tiene READY** ni se edita código ahora.
- Prohibido en S0B1C: `FileActiveGenerationPointer.compareAndSet`, bootstrap phase `SWITCH_PREPARED`, `GenerationSwitchCoordinator.switch/recover` sobre target real, replay-fence installation, `markMaterialWritesAccepted`, writes SQL16 y cualquier efecto financiero.

## B5 — Auditoría adversarial y decisión de permiso
Futuros tests dirigidos con fixture canónica J1+INTENT+recibo (no mocks que regresen `true`) deben cubrir:
1. Aceptar SOLO operación y puntero full correctos; operación extraña, target igual con pointer sequence ABA, J1/ticket distinto, INTENT cambiado y recibo corrupto ⇒ STOP.
2. Root lease ocupado/revocado, owner falso, foreground expirado, material gate en carrera y host abierto ⇒ STOP sin pointer CAS.
3. Cinco bases reales; reader ACTIVE16 read-only distinto de stage y `immutable=1`; schemas, Kitchen seis secciones, WAL sidecars sin frames materiales; symlink/hardlink, WAL con frames, journal inesperado ⇒ STOP.
4. Crash antes de validación, entre cada DB, después de abrir/cerrar y después de revalidar recibo; recovery no publica recibos ausentes, no reabre con autoridad implícita ni enciende SQL16.
5. Callback falso / `true` prefabricado / recibo S0B1B reciclado no habilitan switch; journal VALIDATED y puntero SQL15 deben permanecer idénticos byte a byte.
6. Exigir que futura S1 cubra frontera `SWITCH_PREPARED`, crash tras publicar pointer antes de journal, `HEALTH_VERIFIED`, rollback sólo si `materialWritesAccepted=false`, y prevención de rollback tras writes; S0B1C NO certifica S1.
7. Preflight de rutas exactas, guard en SHA, CI + XML originales si B6 llegase a autorizarse, Android API35/APK/G15 separados.

**Disposición B5:** B1–B5 preparados documentalmente, **NO READY / BLOCKED para B6** hasta resolver identidad de admisión + lease a través del límite del booleano y demostrar fixture ACTIVE16 read-only real sin switch. La siguiente actividad permitida es revisar y cerrar ese delta de interfaz/fixture y emitir una autorización individual sólo tras guard documental satisfactorio. No heredar permiso S0B1B.

Estado al cierre documental: S0B1C B6 NOT_RUN, B7 NOT_RUN, Android/G15 NOT_RUN, SQL16 ACTIVE y S1 OFF. No se declara PASS funcional ni prueba JVM nueva.
