# FARO V5 — W05-A3 B3C3B SHA256 original del target: B7 PASS scoped, XML57

Fecha Argentina 2026-12-01, rama `work/s3-night-20261102`, unidad `S4_W05_A3A1C4J2S1B1D2B0B3C3B_ORIGINAL_TARGET_SHA256_READONLY_DEV`.

**B7 PASS acotado Linux/JDK21 DEV-only:** bytes de cinco DB SQL16 target leídos en SecureDirectoryStream bajo un único owner cooperativo, fingerprint `SHA256(SHA256(db1)||...||SHA256(db5))` cotejado contra targetHash del J1+INTENT original. No verifica SQLite WAL semántico, SQL15 source hash, PRE/POST, C4J1 migración, CAS, SQL16 ACTIVE o Apply.

## B7 — auditoría independiente de CI y XML original

- B1–B5 diferencial GO condicional: `docs/v5/FARO_S4_W05_A3_B3C3B_TARGET_ORIGINAL_FIVE_SHA_B1_B5_20261201.md` blob `0fcfef428ff6de591ded97ad8b239d999dfcd2a3`. Auditorías hermanas B3C3C `d04fd70652e718faaadb023c7ed8b4fc5abad98d` y D2B1 `59027e81d5450fc1adb7f7417065a88333a1d7c6` quedan NO-GO global; no se adelanta su B6. Preauditoría checkpoint `f76cbebfa9bc6f3b60b051a9c5018ac1699f6482` guard `46572331120` completed SUCCESS.
- READY exclusivo exact4 en `9dde260f1379d664bfe86d52d499f1e52a415f4f`; guard READY `46572481821` completed SUCCESS. Preflight `FARO_PROTOCOL_PREFLIGHT_PASS` del HEAD padre exacto ejecutado en la CI.
- B6 `cb85136bf0e5cf3335c4f372b821166ace8a15fd` con mensaje `FARO-UNIT:S4_W05_A3A1C4J2S1B1D2B0B3C3B_ORIGINAL_TARGET_SHA256_READONLY_DEV` y exactamente cuatro rutas:
  1. `v5/maintenance/src/main/kotlin/ar/com/faro/v5/maintenance/FileSql16DevExistingRecordSnapshotReader.kt`, blob `037f88757f073b5a47ec9dd371ee90c97dccb269`: expone sólo `targetHash` en DTO original J1/INTENT internamente coherente, conserva todas las otras lecturas.
  2. `v5/maintenance/src/main/kotlin/ar/com/faro/v5/maintenance/FileSql16DevRootLeaseOwner.kt`, blob `d0b3caee769db548f321df38512109780d9d5e4f`: lee cinco DB target con SDS anclado, NOFOLLOW_LINKS, fileKey/nlink/size, cap DEV 64 MiB por DB y digest incremental, validando ticket, phase/fence/pointer y perfil WAL pre/post sin CREATE ni canal/lease/callback transferible.
  3. `v5/maintenance/src/test/kotlin/ar/com/faro/v5/maintenance/Sql16DevOwnerOperationPhaseBindingT2Test.kt`, blob `5206b9eb10f00e9a4392fb41dd1ce885496c8426`: ocho pruebas nuevas B3C3B y 49 casos previos afectados.
  4. `.github/workflows/faro-v5-s4-w05-a3-b3c3b-original-target-sha256.yml`, blob `e96e5b2833c23134d37c9032caa4bd7597ceb7ea`: CI exact4, Java21, Gradle y verificador XML con artifact siempre.
- Guardia B6 `46572731237` **completed SUCCESS**, misma HEAD. Workflows B3B1B1/B3B2/D2A/B3C3A/B3C0/B3B0/B3B1B0/B3A/B3B1B2/B3C1 no ejecutaron pruebas por `FARO-UNIT` ajena; **SKIPPED, no se cuentan como PASS**.
- CI B3C3B `46572731085` **completed SUCCESS**, job `142387551159`, preflight `FARO_PROTOCOL_PREFLIGHT_PASS`, Gradle `BUILD SUCCESSFUL`, verificador `B3C3B_ORIGINAL_XML_8_NEW_49_IMPACTED_PASS_57_OF_57`.
- Artifact original GitHub `15450828736`, `faro-b3c3b-original-target-sha-original-xml-57`, ZIP 1622 bytes, digest `sha256:bc9139431219fb00a29c9363639bda39b47b6f1d6d412870ad096edb978f4b8a`. Descarga independiente en contenedor, SHA256 ZIP **idéntico**. Un original XML `TEST-ar.com.faro.v5.maintenance.Sql16DevOwnerOperationPhaseBindingT2Test.xml` analizado: **tests 57, failures=0, errors=0, skipped=0**, nombres únicos. Recuento: B3B2 16 + B3C0 12 + B3C1 12 + B3C3A 9 + B3C3B 8. **8 nuevas y 49 de regresión**, no 57 nuevas.

## Alcance, riesgos, siguiente bloque

El digest detecta bytes target distintos del ticket original durante la observación cooperativa; no garantiza snapshot atómico frente a escritores externos, fileKey(Path) no equivale a fstat completo sobre descriptor, FileLock es advisory y `closedDevHost` proviene del caller. No acreditado origen SQL15, 5 DB SQLite reopen WAL físico, host real Android, secuencia rollback N+2 o C4J1 migrado. Resultado DTO no serializable como credencial de Apply; nada habilita SQL16 ACTIVE.

**NEXT B3C3C0:** auditoría diferencial B1–B5 específica del hash original de las cinco DB SQL15 source, precursor SQL15 COMPLETED, bajo el mismo owner no-creador. El plan matriz B3C3C y D2B1 ya fue publicado; no reauditar el bloque global. Luego B3C3C1 WAL físico y D2B1 owner único. S1B2 cinco CAS ID-only y S1C–E siguen NO-GO. V2 productiva, SQL16 ACTIVE, pagos, Apply, stock real, Auto/Noche OFF; main/V4.4 intactos.

Cierre: consumir permiso READY B3C3B a BLOCKED, B7 evidencia verificada, writer RELEASED y guard checkpoint final obligatorio; no afirmar cierre final si ese guard falla.
