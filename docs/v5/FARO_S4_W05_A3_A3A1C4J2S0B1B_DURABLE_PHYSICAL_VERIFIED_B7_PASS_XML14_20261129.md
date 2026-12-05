# FARO V5 — W05 A3 A3A1C4J2S0B1B · B7 PASS SQL16 PHYSICAL_VERIFIED DEV-only

Fecha local: 2026-11-29. Unidad `S4_W05_A3A1C4J2S0B1B_SQL16_DURABLE_PHYSICAL_VERIFIED_RECEIPT_DEV`. **Código B6 verificado: `36e4daa212d4f3b8a0ef19de15ccada17d8171ba`**.

## B7 — resultado auditado
**PASS DEV exclusivamente para el recibo durable `PHYSICAL_VERIFIED_DEV_ONLY`**, no habilita SQL16 ACTIVE, `preSwitchAdmissionPort`, S1 switch ni rollback.

1. Preauditoría B1–B5 original `docs/v5/FARO_S4_W05_A3_A3A1C4J2S0B1B_DURABLE_PHYSICAL_VERIFIED_B1_B5_20261129.md` blob `4aa0b48d5646ecff487a390bd1db67baddb8de4b`. Checkpoint documental `761cad7d8971e6ba4e856bfd212117ca5fe57f68`; guard documental `46295027010` COMPLETED SUCCESS.
2. Permiso READY exact4 publicado en `99f2447d870704bc42322bad2ebe3a98919c7263`; guard permiso `46295153698` COMPLETED SUCCESS. B6 sólo 4 rutas:
   - `v5/store/generation/src/main/kotlin/ar/com/faro/v5/generation/FaroV5GenerationStoreGraph.kt` blob `9355371613a097b5d2693445aed525417d3f24cd`;
   - `v5/store/generation/src/main/kotlin/ar/com/faro/v5/generation/FileSql16WalPhysicalVerificationReceiptDev.kt` blob `3e2c6c8e4732228ea1b8a43c8c2cf03231a96ff9`;
   - `v5/store/generation/src/test/kotlin/ar/com/faro/v5/generation/FaroV5Household16WalPhysicalVerifiedReceiptTest.kt` blob `ce23119cf6584e192be55da662d9bba9f911c2b6`;
   - `.github/workflows/faro-v5-s4-w05-a3a1c4j2s0b1b-physical-verified.yml` blob `b97dd65c29a693547b15722935487d58d43f0b3f`.
3. CI dirigida EXACT SHA `36e4daa212d4f3b8a0ef19de15ccada17d8171ba`: `46295408942` COMPLETED SUCCESS; job `141448146651` COMPLETED SUCCESS; Gradle BUILD SUCCESSFUL in 3m37s; preflight `FARO_PROTOCOL_PREFLIGHT_PASS` contra el padre READY exact4.
4. XML JUnit ORIGINAL `S0B1B_DURABLE_PHYSICAL_VERIFIED_XML_PASS (14, 0, 0, 0)`, artefacto original ID **15324485441**, `w05-a3a1c4j2s0b1b-physical-verified-original-xml`, 973 bytes, no expirado al verificación. No pruebas inventadas ni pruebas Android/G15.
5. Guardia de código original `46295408871` COMPLETED SUCCESS para SHA `36e4daa212d4f3b8a0ef19de15ccada17d8171ba`. Writer se liberó tras B6 (epoch2377). Para B7, liberar epoch2378 y esperar guard independiente al checkpoint final.

### Semántica certificada
- Se ejecuta siempre el lector físico preexistente S0B1A sobre **cinco archivos SQLite SQL16 originales canónicos** en `@TempDir`; `requireStrictV2StoreSchemas` y `Kitchen six sections` se comprueban bajo mismo ledger/root lease y `fence`. No scratch ni `immutable=1`.
- **Sólo después** de cinco reads auténticos y el fencing completo se publica un recibo nuevo en `bootstrap/sql16-wal-physical-verified/verified-<sha256(op)>-00000000000000000001.bin` con temp, `force(true)`, `ATOMIC_MOVE`, fsync del directorio, checksum SHA256 final y registro inmutable por operación. Se liga al ID de operación, secuencia+generación SQL15, SQL16 target, SHA256 del ticket original J1, SHA256 del INTENT durable y SHA256 individual de los 5 DB en orden canónico.
- **Antes de publicar** el recibo, un crash simulado deja sólo INTENT: `inspect` retorna null y nunca eleva la fase; una nueva inspección física completa permite publicar.
- **Después del fsync**, un crash simulado deja un recibo válido que `inspect-only` reabre idempotentemente sin abrir SQLite ni crear records. Una alteración invalida el recibo sin sustitución.
- Negativos reales JVM: corrupción del recibo, DB, ticket J1 o INTENT, ABA del puntero, material WAL frame, sidecar linked, symlink del recibo, revocación del owner, root lease ocupado. Se rechazan sin switch, material writes ni rollback manual.
- S0B1B NO certifica resistencia a disco malicioso capaz de reescribir hashes con acceso equivalente al proceso, ni sincronización multi-DB transaccional; es un recibo durable de lectura bajo contrato de root lease único y stage SQL16 no ACTIVE. No confundir SHA256 con firma criptográfica.

### Límites, nueva puerta
El estado `PHYSICAL_VERIFIED_DEV_ONLY` es **evidencia de desarrollo**, no autoridad de cambiar puntero. Sigue faltando **S0B1C**: auditoría de la futura `preSwitchAdmissionPort` y coordinación de `SWITCH_PREPARED`/startup recovery, reglas de rollback seguro, leases, puntero CAS y recepción de stores al activarse. Preauditar cada etapa con B1–B5 y READY exacto; no usar este recibo para activar SQL16 por sí solo. Una prueba en G15 / APK real queda pendiente de una unidad explícita.
V2 productiva, stock real, pagos, Auto/Noche, SQL16 ACTIVE, main/V4.4, tareas nocturnas y APIs pagas permanecen OFF.

**DISPOSICIÓN B7: PASS SCOPED DEV 14/14, CI + código guard confirmados.** Consumir permiso a BLOCKED, registrar el puntero, liberar writer CAS epoch2378 y corroborar guard del cierre.
