# FARO V5 · P1 G1B1 · Household15 stock one-shot read root lease
Base `bc63f42f4cca42aff9b2a6bb1db6643c25d04fa7`, 2026-12-02. **B1–B5 integral diferencial, no READY/B6/B7 por sí solo.** No reabrir unidades H11/H12/H13/H14 certificadas.

## B1 — Evidencia directa y límites
- `FaroV5Household15DevStockReadHost.read()` valida `currentGrant`, raíz y luego llama `gate.withMaterialWrite { readPinned(root) }`. `readPinned` comprueba full pointer, ticket completo y `currentGrant` antes y después de solicitar al inspector; un fallo se transforma en `Hidden.UNAVAILABLE`, sin autorización de Apply.
- `FaroV5GenerationStoreGraph.inspectActiveHousehold15DevReadOnly` **también** entra a `materialWriteGate.withMaterialWrite` y recién dentro abre `finance9-dev-root.lock` con `FileChannel.open`/tryLock. El lease local no usa el registro root/fileKey y el `finally { channel.close() }` libera aun ante fallo de `RealityStore.close()`, que ya dispone de tracking nativo `StoreCloseUnverified`.
- La inspección valida canonical generation, los cinco archivos/sidecars de perfil, WAL activo y esquema SQL15; sólo abre un `RealityStore` transitorio para snapshot. No crea grafo de cinco owners, no conserva sesión ni puerto de stock writable.
- `FaroV5Household15DevStockReadHostTest` tiene seis pruebas previas: stock por principal + WAL, revocación de grant, ABA de full pointer, ticket incompleto/corrupto, SQL14 rechazado y root ocupado/WAL aliased.

## B2 — Reutilización
Reusar `FileDevRootLease.acquire(root,SingleProcessMaterialWriteGate)`, liveness READ reentrante, retención fuerte de cuarentena, el mismo `finance9-dev-root.lock`, `RealityStore.close()` rastreado y la proyección SQL15 anterior. No usar `graph.closeVerifiedDev()` para un inspector que sólo posee Reality transitoriamente. V4.4 no ofrece equivalente a SQL15 WAL/root lease actual.

## B3 — Cambio funcional coherente
1. El caller one-shot deja de envolver `readPinned` en otro `withMaterialWrite`: el inspector será dueño de adquirir lease en **WRITE antes del READ**. Validar gate concreto `SingleProcessMaterialWriteGate` y raíz canónica; si ocupado, denegar sin SQLite.
2. Inspección bajo `materialWriteGate.withMaterialWrite` una vez adquirido el root lease. `fence` consulta `rootLease.requireLiveForMaterialAdmission()`, `ownerAdmission`, completed ticket y full pointer; las comprobaciones existentes del archivo/schema/WAL quedan iguales. El retorno del snapshot se produce luego de `RealityStore.use` con cierre rastreado.
3. Fuera de READ (sin ascenso) ejecutar `rootLease.requireLive()` y `rootLease.close()` tras cierre bueno. Si se abrió preflight o Reality y hay falla, cuarentena irreversible con causa; si falló antes de tocar SQLite, liberar correctamente. Asegurar que `StoreCloseUnverified` no sea traducido a simple Hidden sin retener OS lock. No conservar el lock por error inocuo en `currentGrant` anterior al inspector.
4. Evitar doble adquisición por callers; ningún path de H15 debe seguir envolviendo la nueva adquisición en READ. Probar que un segundo gate no entra durante callback admitido dentro del inspector, que el cierre deja libre la raíz y que WAL inválido tras empezar inspección retiene cuarentena. No trasladar estas garantías a otros openers que siguen con canal propio.

## B4 — Paquete y aceptación
Unidad `S4_W05_A3_P1_G1B1_H15_ONESHOT_SHARED_LEASE_DEV`. Cuatro rutas exactas:
1. `v5/store/generation/src/main/kotlin/ar/com/faro/v5/generation/FaroV5GenerationStoreGraph.kt`
2. `v5/store/generation/src/main/kotlin/ar/com/faro/v5/generation/FaroV5Household15DevStockReadHost.kt`
3. `v5/store/generation/src/test/kotlin/ar/com/faro/v5/generation/FaroV5Household15DevStockReadHostTest.kt`
4. `.github/workflows/faro-v5-s4-w05-a3-p1-g1b1-h15-oneshot-lease.yml`

Añadir dos tests a los seis previos: bloqueo de segundo gate mientras callback mantiene inspector vivo (latches acotados) y cuarentena luego de WAL aliased. Gradle Java21 `:store:generation:test --tests ar.com.faro.v5.generation.FaroV5Household15DevStockReadHostTest`, XML originales 8/8, 0 fallos/errores/skips. Preflight exact4 padre READY y guardia; B7 con original ZIP SHA256/XML, writer CAS liberado antes de CI.

## B5 — Dictamen adversarial
**GO CONDICIONAL sólo para el inspector one-shot H15 y sus cuatro rutas**, después de la certificación del B7 anterior y de guardia documental + READY separados. No se autoriza cambiar `FaroV5Household15Evidence2DevJournaledCutover`, clases H16, Apply, stock real ni otros openers. Las pruebas locales con dos gates no equivalen a exclusión de un proceso no cooperante; cubrir con G4 aparte. La clasificación `Hidden.UNAVAILABLE` oculta errores al UI pero jamás justifica soltar el lease ante cierre incierto.
**NO-GO G1B/P1**: grafo de sesiones/aperturas Household10–16, cutovers y selector común, API35 y G2–G5 pendientes. SQL16 ACTIVE, V2 productiva, pagos, stock real y Auto/Noche OFF.
