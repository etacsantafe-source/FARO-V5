# FARO V5 — P1 G1B0 — B7 PASS acotado, lease normal V2 Core DEV

Fecha local: 2026-12-01. Rama `work/s3-night-20261102`.
Unidad: `S4_W05_A3_P1_G1B0_COREDEV_ROOT_LEASE_DEV`.
Código funcional certificado: `5f62f18974c864da12bbae7801c8e74de4334dc2` (exactamente 3 rutas con línea FARO-UNIT).
**B7: PASS SCOPED** solamente para la apertura normal `v2CoreDev` de un host de cinco SQLite bajo lease cooperativo de raíz. **G1B GLOBAL, SQL16 ACTIVE, PRE/POST, C4J1/D2B1 y Apply: NO-GO.**

## B7 — auditoría final independiente y originales

1. B1–B5 integral `docs/v5/FARO_S4_W05_A3_P1_G1B0_COREDEV_ROOT_LEASE_PACKAGE_B1_B5_20261201.md` blob `4b2e04a4eb8e48a3ba38b98b355d9fce1378d325`, guardia `46791227914` SUCCESS, B5 GO restringido a G1B0. Permiso READY de 3 rutas, commit `d41995633779f5a4eae991e435cd8a4e62a2ba91`, guardia `46791402828` SUCCESS. Código exacto `5f62f18974c864da12bbae7801c8e74de4334dc2`, guardia `46791706489` SUCCESS. Preflight en CI PASS contra el permiso del padre.
2. CI específica G1B0 `46791706357`, job `143155508075` SUCCESS. Artefacto ORIGINAL `15562487315` (ZIP descargado y abierto independientemente); contiene exactamente `TEST-ar.com.faro.v5.app.FaroV5V2CoreDevRootLeaseTest.xml`. SHA256 del XML `56b507f6301a7514963883c580b58f0d3066a6f49e4935ce53f41842758e3bda`. XML leído directamente: tests=7, failures=0, errors=0, skipped=0, 7 nombres únicos.
3. Nombres originales verificados: `normalSessionKeepsPhysicalRootLeaseAndRejectsSecondHost`; `symlinkedLockTransportIsRejectedBeforeBootstrap`; `symlinkedRootIsRejectedBeforeTransportOrBootstrap`; `foreignRootLeaseRejectsFreshBootstrapBeforeAnyJournalOrStore`; `sessionClosesIdempotentlyAndRestartReusesSelectedGeneration`; `foreignLeaseOnCommittedRootDeniesWithoutChangingFiveStoreBytes`; `hardlinkedLockTransportIsRejectedBeforeBootstrap`. No contar pruebas superpuestas de suites previas como nuevas.
4. Regresión V2 Core dirigida `46791706143` SUCCESS, job `143155507625`: XML original comprobado por workflow con `V2_CORE_DEV_SEARCH_SESSION_XML_PASS 10/10`, `G5_REAL_HOST_FOUR_OWNER_XML_PASS 1/1`, `M2_DEBUG_T4_RELOCATED_XML_PASS 7/7`, `S3_A1_SCHEMA7_GENERATION_XML_PASS 17/17`; compilación DEV y packaged manifest PASS. Scope de esas suites no se amplía a G1B global.
5. APK aislada `46791706151` SUCCESS, job `143155507889`, artefacto `15562008469` descargado e inspeccionado: único `app-v2CoreDev.apk`, 67456207 bytes, SHA256 `f4a2bb486ebbacec502b8e0ed64cc2893fe242d77d37443f72cc4aa793056c48`. GitHub Actions verificó firma, paquete `ar.com.faro.alpha.v2coredev`, launcher único y ausencia de uses-permission. Build DEV, NO instalación física del G15 ni test Android instrumentado específico del lease.
6. Writer CAS: adquirido para el código en época 2645 y liberado antes de CI; guardia del código SUCCESS. Este cierre documental se publica bajo CAS época 2646 y exige posterior liberación y nueva guardia documental propia. No retener writer durante CI.

## Alcance funcional efectivamente probado

En el camino `w01Finance9=false`, la sesión Core DEV adquiere `finance9-dev-root.lock` previamente a bootstrap/journal y los cinco stores, comprueba root real y transport regular sin alias, utiliza el locator existente `UnderFinance9DevLease`, evita doble `FileLock` en el camino Finance9, conserva el lease hasta después de cerrar graph, deniega segunda sesión o lock foráneo, libera al finalizar, y no deja bootstrap nuevo bajo lock ajeno. Tests adversariales de hardlink/symlink y bytes de cinco DB normales PASS en scope JVM Linux. No se prometió prevención contra escritor malicioso que ignore bloqueo advisory.

## Siguiente paquete G1B1 — inventario de raíz, preparación B1–B5 diferencial (NO-GO)

Las rutas compilables que todavía requieren coordinación/atestación bajo un mismo contrato antes de G1B global:
- `FaroV5Finance9DevCutoverRuntime.kt` blob `8dd3d150da134912dca0e7aac5f0ec5995691fc1`: dispone de lease histórico de Finance9, pero no equivale a la comprobación dura de identidad de transporte y proceso ajeno.
- `FaroV5Household10DevCutoverRuntime.kt` blob `803ad8b94e4dd30df6b0776b4c9f2a47e3563a4f`: usa mismo nombre de lock, sin demostrar cierre global.
- `FaroV5GenerationStoreGraph.kt` blob `576f731a3bf3dbd0c84f1c9a147382be6556fb53`: entrypoints Household10/12/13/14/15 y candidatos SQL16, con propiedad propia de canal o préstamo; revisar nlink, fileKey, pointer ABA y lifetime exacto de graph en bloque.
- `FaroV5Household11ActiveDevReadHost.kt` blob `29bcac0f31434f2a2b23e6c61b782d86d316d8cd` y `FaroV5Household11Evidence2ActiveDevReadHost.kt` blob `daf88c2bfa3842aa879d714fd2412aac1052e463`: lectores Android Reality con lease, distintos gates de clase; no asumir equivalencia entre read-only y no-mutación de WAL.
- `FaroV5Household12ActiveDevReadHost.kt` blob `b89a404140d10e86dd19c43ab09c929a948003c8`: revisitar transporte/close y apertura de graph.
- `FaroV5ActiveGenerationGraphOwner.kt` blob `d690f6ea59c6f94ad5c3e9dd966542b43994ad73` y `FaroV5MaintenanceRuntime.kt` blob `a39960af29569edbafc6a8d3ebd34c18d5b724bb`: openers generales, export/backup/restore y owner lease todavía no unificados.
- `FaroV5FiveStoreBackupCapture.kt` blob `5c6dd7f2ea2653170015ecb1a49770cdb9e6491f` y `FaroV5FiveStoreStagedRestore.kt` blob `3d24c3a0ea3384ef34f312ff8309cfd051dbcc50` pertenecen a `v5/store/generation`; callbacks de backup/restore requieren atribución a sesión/owner, no necesariamente nuevos escritores de active.
- G2/G3/G4 siguen preparados READ_ONLY; G5 integración NO-GO hasta inventario cerrado, exclusión real y pruebas agrupadas. No saltar de la prueba JVM7 de G1B0 a una afirmación global G1B/Android API35.

## Cierre y condiciones
**B7 PASS scoped G1B0, permiso consumido/BLOCKED**; próxima unidad G1B1 NO READY. Sin cambios de `main`/V4.4, V2 productiva, SQL16 ACTIVE, Auto/Noche, pagos, stock real, Apply, sin APIs pagas ni acceso G15. Otros workflows disparados sobre el SHA pueden continuar; sus resultados no se extrapolan a B7 sin verificación.
