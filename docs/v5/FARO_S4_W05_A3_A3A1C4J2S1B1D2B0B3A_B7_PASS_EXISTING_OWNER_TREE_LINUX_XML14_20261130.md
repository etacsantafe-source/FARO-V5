# FARO V5 — B3A B7 PASS acotado: Maintenance owner sobre árbol preexistente sin CREATE, Linux/JDK21

Fecha 2026-11-30. Repositorio `etacsantafe-source/FARO-V5`, rama `work/s3-night-20261102`.
Unidad `S4_W05_A3A1C4J2S1B1D2B0B3A_EXISTING_OWNER_READ_TREE_DEV`.
**B7 PASS SCOPED Linux/JDK21 DEV ONLY**; sin integración C4J1, PRE/POST, root-owner productivo, SQL16 ACTIVE, CAS, Apply, stock o pagos.
SHA código de owner y tests realmente ejecutados: `3ff8cd03856d2c66c173cd550aaf6c0db325d2a4`.
SHA del arreglo de CI legacy con ese código SIN cambios: `131d240fdad75b4e598cd2f226653463862dfc9a`.

## B7 — evidencia verificable
- B1–B5 unificados D2B0B3: `docs/v5/FARO_S4_W05_A3_A3A1C4J2S1B1D2B0B3_UNIFIED_DELTA_B1_B5_20261130.md`, blob `a643c19d96e15c71a669b34755326548d245a13f`. Disposición global NO-GO, solo B3A GO condicional. No repetir B7 de D2A/B0A/B0B1/B0B2A/B0B2B1/B0B2B2.
- Preauditoría B3A guard `46449040925` SUCCESS; permiso original READY exact3 parent `ab9ca4ccb498b79645f5f39bb8c134350a70daa8`, preflight en CI de la misma unidad PASS.
- Código B3A SHA `3ff8cd03856d2c66c173cd550aaf6c0db325d2a4` introduce `FileSql16DevRootLeaseOwner.acquireExistingReadTreeDevOnly`: usa SecureDirectoryStream + NOFOLLOW_LINKS para directorios requeridos y ticket, un FileLock preexistente abierto con `WRITE|NOFOLLOW_LINKS` **sin CREATE**; conserva legacy `acquire`. No publica ni lee contenidos de pointer, journal, ticket, INTENT o stores, no retorna witness PRE/POST ni FileChannel raw al caller.
- Guardia funcional del SHA `46449646578` SUCCESS. CI específica `46449647012` SUCCESS, job `141956340552` SUCCESS, Gradle BUILD SUCCESSFUL. Paso explícito `Verify two original JUnit XMLs and exact 9 plus 5 cases` SUCCESS, prueba JUnit original **9 nuevas + 5 regresión D2A impactada = 14/14**, failures=0, errors=0, skipped=0, nombres exactos. Marca `B3A_OWNER_EXISTING_TREE_ORIGINAL_XML_9_NEW_PLUS_5_REGRESSION_PASS` en logs.
- Artefacto original JUnit XML de las 2 suites: ID `15393127664`, nombre `faro-b3a-existing-owner-original-xml`, ZIP SHA256 `7fbd303a732366a860e04283179bf4e32aed3491256f12ce85595bf5f785a80d` (hash ZIP, no XML raw).
- Nueve pruebas nuevas: (1) árbol completo, lock y tickets preexistentes sin nuevas entradas, (2) falta lock sin crear, (3) falta replay-fences sin mkdir, (4) falta journal sin mkdir, (5) falta INTENT dir sin mkdir, (6) symlink bootstrap rechazado sin mutar alias, (7) symlink replay dir rechazado, (8) ticket faltante no creado, (9) root renombrada invalida owner. Cinco pruebas D2A históricas se reejecutaron sólo por modificación real del mismo source y preservan su comportamiento.
- Incidencia de CI antigua: workflow D2A `46449646455` FAILURE en preflight antiguo que exigía READY D2A exact1 tras cambio B3A exact3. **Nunca ejecutó ni falló tests Kotlin**; disposición B7 RED_FIX1 documentada en `docs/v5/FARO_S4_W05_A3_A3A1C4J2S1B1D2B0B3A_B7_RED_FIX1_LEGACY_WORKFLOW_UNIT_ROUTING_20261130.md` blob `e7da8a52ed760f8c247335f5cbbba9f18babf6d6`.
- Guardia de auditoría RED_FIX1 `46450327002` SUCCESS, nuevo permiso READY exact4 `150783499ddc0f17e5ec4ce9cdd5c99c9fbbe0b1` y guard `46450573262` SUCCESS. Commit de reparación `131d240fdad75b4e598cd2f226653463862dfc9a` cambia **solo** el workflow histórico D2A y pone condición job-level para ejecutarlo únicamente con `FARO-UNIT:D2A`; no se reejecutaron 14 tests porque ningún código Kotlin cambió.
- Guardia del commit final de reparación `46450855740` **SUCCESS** en SHA `131d240fdad75b4e598cd2f226653463862dfc9a`; workflow D2A `46450855743` completed con conclusión **SKIPPED** intencional por unidad distinta. No equivale a un PASS de la suite D2A en ese SHA; la regresión D2A 5/5 sí fue incluida en CI B3A sobre el código inalterado. No quedan CI rojas nuevas del SHA de reparación conocido.

## B7 — alcance certificado y restricciones
**CERTIFICADO sólo:** preflight real del owner Maintenance sobre árbol DEV Linux/JDK21, sin CREATE ni mkdir en el entrypoint nuevo, con alcance de estructura estática y owner FileLock único cooperativo. Permiso original B3A y redfix consumidos/BLOCKED; no autoriza repetir suites ni emitir READY para otras unidades.

**NO DEMOSTRADO:** ausencia absoluta de TOCTOU/ABA durante rename o entre comprobaciones; que FileLock advisory detenga escritores no cooperantes; identidad autenticada del host (`closedDevHost` proviene del caller); contenidos, secuencia/fase de ticket/pointer/journal/INTENT y hashes cinco bases; WAL físico Android; cutover SQL16, CAS no-replace, rollback o producción. `FileSql16WalIntentLedger` y C4J1 todavía usan constructores mutantes, y C4J1 sigue con root lease propio. No habilitar PRE/POST ni SQL16 ACTIVE.

**Siguiente subunidad real:** `D2B0B3B`, delta B1–B5 único para lector tipado de TODOS los records PRE/POST bajo owner existente, con operationId, FULL origin/selected, target, J1 ticket, journal phase, INTENT immutable, descriptor(s) y replay fence, sin callback arbitrario ni raw FileLock, sin construir directorios por lectura. No reutilizar READY B3A; B3B solo puede pasar a B6 si prueba el recorrido real y tiene guard/permiso exacto. Después B3C scopes PRE/POST efímeros, luego D2B1 migración C4J1. D2B2, S1B2, S1C–S1E siguen pendientes.

V2 productiva, SQL16 ACTIVE, Apply, pagos, stock real, Auto/Noche, G15 físico OFF. `main` y V4.4 intactos.
