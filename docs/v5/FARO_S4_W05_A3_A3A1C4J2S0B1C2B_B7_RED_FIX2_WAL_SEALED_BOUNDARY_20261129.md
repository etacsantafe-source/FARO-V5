# FARO V5 — W05 A3A1C4J2S0B1C2B · B7 RED_FIX2, frontera WAL vs SEALED (DEV)

Fecha local: 2026-11-29. Rama `work/s3-night-20261102`. Unidad exacta `S4_W05_A3A1C4J2S0B1C2B_SQL16_BORROWED_ROOT_PRE_POINTER_WITNESS_DEV`. Código observado `c62920086cb357b70c40a185a162b3f7fafe9211`.
**B7 RED_FIX2 — NO PASS, 22/26 pruebas JVM PASS.** NO SQL16 ACTIVE, switch/CAS, escritura SQL16, stock real, pagos, V2 productiva ni Auto/Noche.

## B1 — evidencia directa de la ejecución
- CI `46321961143`, COMPLETED FAILURE en SHA `c62920086cb357b70c40a185a162b3f7fafe9211`; job `141531883249`. La compilación Kotlin principal y de tests COMPLETED; falló `:store:generation:test`, no preflight ni compilación.
- ZIP **original** XML de GitHub Actions `15334995456`, contiene exactamente dos suites: `FaroV5Household16BorrowedRootPrePointerWitnessTest` tests=14, failures=4, errors=0, skipped=0; `FaroV5Household16ActiveCompatibleReaderTest` tests=12, failures=0, errors=0, skipped=0. Total 22/26 PASS. Los cuatro positivos de la suite nueva esperaban `VALIDATED_ONLY` y recibieron `BLOCKED`: `BorrowedOwnerReadsFiveCanonicalStoresWithoutSwitch`, `RestartReobservesSameReceiptWithoutNewRecord`, `SecondAcquireIsRejectedWhileBorrowedOwnerStillRuns` e `InjectedCrashDuringActiveReadDoesNotPublishGrant` (segundo intento después de crash). No XML limpio => no B7 PASS.
- Guardia del mismo código `46321961121` SUCCESS, writer remoto RELEASED epoch2400. RED_FIX1 de compilación del enum Companion está resuelto; no reabrirlo.

## B2 — análisis de compatibilidad y fuente exacta
- `FaroV5Household16Evidence2DevJournaledCutover.inspectBorrowedRootPrePointerDevOnly` llama a `requireBacking` dos veces. Ese chequeo histórico es para PREPARACIÓN `SEALED`, invoca `FaroV5Household16PreCutoverReadback.verifyOnly`, y éste llama a `FaroV5Household12PurchaseSql12Port.requireSealedStage`, que rechaza TODO archivo `-wal`, `-shm`, `-journal`.
- La preparación S0B1B y el lector C1 realmente abren cinco SQLite canónicas WAL-aware; el contrato `FileSql16WalIntentLedger.requireBacking` permite metadata `-shm` temporal y WAL vacío (<=32 bytes), pero **rechaza frames materiales**. El recibo S0B1B autentica J1, INTENT, full SQL15 pointer y los cinco hashes de DB. Por ello volver a imponer `SEALED` sin sidecars en esta etapa es una condición incompatible con el camino C1 que ya tiene 12/12 PASS. Los XML no revelan la excepción interna porque C4J1 convierte excepciones a `BLOCKED`; ésta es una **hipótesis causal delimitada por los dos contratos** que deberá demostrarse pasando la suite.
- C4J1 debe conservar el validador SEALED para `authorize/inspectPrepared/advanceValidated` (sin cambios). Sólo el método PRE prestado debe usar el ledger/recibo WAL-aware, sin crear bypass.

## B3 — alternativas
A. Borrar `-wal/-shm` para forzar SEALED: DESCARTAR, destruiría evidencia del estado físico y WAL.
B. Cambiar `requireSealedStage` globalmente: DESCARTAR, reabre permisos históricos certificados.
C. Ignorar J1, archive/passphrase o utilizar un callback `true`: DESCARTAR, degrada identidad.
D. **ADAPTAR** sólo el método PRE de C4J1: autenticar el V13 original con passphrase, confirmar SHA del archivo en ticket y fuente `snapshot.matchesSource(origin)`, y delegar la revalidación física del ticket/J1, INTENT, predecessor SQL15, pointer completo y cinco hashes al ledger prestado + recibo S0B1B + lector activo-compatible. Revalidar pointer/journal/foreground antes y después; no repetir el validador SEALED fuera de su fase.
E. Alterar fases, activar SQL16 o unificar testigos POST en este fix: DESCARTAR.

## B4 — alcance de RED_FIX2 (dos rutas exactas)
1. `v5/store/generation/src/main/kotlin/ar/com/faro/v5/generation/FaroV5Household16Evidence2DevJournaledCutover.kt`: sustituir SOLAMENTE las dos invocaciones `requireBacking` dentro de `inspectBorrowedRootPrePointerDevOnly` por autenticación pura del V13 y comprobaciones en memoria/full pointer/J1 ya cubiertas; el método no debe escribir, adquirir segundo lock ni entregar admission=true. `requireBacking` histórico queda intacto.
2. `.github/workflows/faro-v5-s4-w05-a3a1c4j2s0b1c2b-borrowed-root-pre.yml`: mantener las suites de 14 pruebas nuevas y C1 12, original XML estricto y artifact; revisar preflight/diff a **exact2** si ya es exact2 (sin cambios ajenos), para que el commit de revisión incluya exactamente las rutas autorizadas.

No editar tests certificados, ledger, Graph, pointer, bootstrap journal, otros módulos ni `main`. Si el segundo archivo no requiere cambio semántico, el delta puede usar una actualización documental del workflow (comentario de alcance B7) sin ampliar tests.

## B5 — comprobación adversarial y disposición
Rechazar operación ajena, V13 incorrecto/passphrase incorrecta, origen ABA `generationId+sequence`, ticket/INTENT/recibo foráneos, WAL con frames materiales o journal, root/lease falso, callback/foreground revocados, stop/crash y reutilización de un scope expirado. Exigir 14/14 de la nueva suite + 12/12 regresión C1 por XML originales, guard exacto SHA, ausencia de mutación pointer y journal. Cada apertura/cierre físico queda en el mismo root lease prestado.

## B7 — disposición independiente de RED_FIX2

**Disposición:** B7 RED_FIX2 del código `c62920086cb357b70c40a185a162b3f7fafe9211`; habilitar B6 de reparación del mismo `S4_W05_A3A1C4J2S0B1C2B_SQL16_BORROWED_ROOT_PRE_POINTER_WITNESS_DEV` con permiso nuevo **READY exact2** sólo tras guardia documental SUCCESS. No certificar PASS hasta CI real. Si el resultado muestra una falla diferente, documentar RED_FIX3 antes de volver a escribir.
