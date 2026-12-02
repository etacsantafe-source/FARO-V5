# FARO V5 · P1 G1B1 · Finance9 mounted graph and root lease DEV

Basado en HEAD `e18f8b15978427f33845e09621f4048dc712fe8a`. Paquete **diferencial** solo para la sesión Finance9 DEV montada, no certificación de sus callbacks transitorios ni del host global.

## B1 — Fuente y brecha específica
- `FaroV5Finance9DevCutoverRuntime.kt` conserva `heldRoots` propio y adquiere directamente `FileChannel.open(root/finance9-dev-root.lock, CREATE, WRITE, NOFOLLOW_LINKS)` + `tryLock`. `requireLive` sólo inspecciona channel/lock; no identidad fileKey ni liveness cooperante.
- `close()` hace `mountedGraph?.close()` best-effort, borra graph y cierra canal en `finally`; una falla de close puede liberar la exclusión sin certificado de los cinco stores. El `catch` tras montar `openCommittedFinance9` también usa cierre legacy. El `checkActive` del `FaroV5Finance9DevCutoverOwner` abre un grafo temporal con `.use` y sus errores pueden colapsar a salud booleana: esa frontera NO está cubierta por este paquete.
- El `FileDevRootLease` compartido ya valida identidad raíz/lock, rechaza doble apertura con registro único y conserva lock en cuarentena. B7 DEV 7/7 `2a306a1c70f99aa6171c7152e7d9fc815865db00`, CI 46834060122, guard 46834060005.
- `FaroV5GenerationStoreGraph.closeVerifiedDev()` ya cierra los cinco owners con error tipado persistente. B7 57/57 `239b01008e80b5c56ff417c0706f0a4f5eea3ceb`; no repetir.

## B2 — Reutilización
Adoptar `FileDevRootLease.acquire(root, gate)` en Finance9, mantener el MISMO nombre y fichero de lock. No cambiar ticket/pointer/Journal, códigos de fase, interfaces de cutover ni la apertura de SQL. Usar `closeVerifiedDev` para el grafo montado y para la limpieza del grafo recién abierto antes de entregarlo al runtime. Reusar el fixture Finance9 y la prueba de proceso extranjero de `FaroV5Finance9DevCutoverRuntimeTest` sin repetir sus escenarios de recuperación.

## B3 — Diseño de un solo dueño
- Sustituir únicamente channel/lock/heldRoots locales del runtime por un `FileDevRootLease` obligatorio adquirido antes de bootstrap y journal. `requireLive` usa la entrada READ reentrante del lease y el flag local closed.
- Al cerrar una sesión con `mountedGraph`, `closeVerifiedDev()` debe ser exitoso ANTES de liberar el lease. Si falla, `quarantineAfterUnverifiedClose(cause)` debe conservar causa, raíz, FileLock y grafo a través de `StoreCloseUnverified`, y nunca liberar por `finally`. Conservación de la causa al intentar cuarentena; no falsear cierre verificado.
- Si la comprobación inmediatamente posterior a un nuevo mount falla, intentar `closeVerifiedDev()` y, si también falla, cuarentena y suppressed del error de cierre respecto de la causa primaria. Si se verifica, liberar únicamente al terminar el host.
- En una adquisición rechazada por `OverlappingFileLockException`, preservar la API pública con un `IllegalStateException` envolvente. Los demás rechazos siguen fail-closed. Esta unidad NO cambia callback health de cutover ni `FaroV5ActiveGenerationGraphOwner` o `FaroV5V2CoreDevAuthority`. No promover SQL16 ACTIVE ni crear writer nuevo.

## B4 — Tres rutas y pruebas originales
Unidad `S4_W05_A3_P1_G1B1_FINANCE9_MOUNTED_LEASE_DEV`. Rutas:
1. `v5/store/generation/src/main/kotlin/ar/com/faro/v5/generation/FaroV5Finance9DevCutoverRuntime.kt`
2. `v5/store/generation/src/test/kotlin/ar/com/faro/v5/generation/FaroV5Finance9DevCutoverRuntimeTest.kt`
3. `.github/workflows/faro-v5-s4-w05-a3-p1-g1b1-finance9-mounted-lease.yml`

Mantener ocho pruebas Finance9 originales; añadir dos: root lease compartido impide reentrada de la primitiva y recupera tras cierre; generación Finance9 montada completa cierra con `closeVerifiedDev` y libera FileLock para otro proceso. Suite JVM 10/10 con XML original y guardia; cero errores, fallas ni omitidas. Probar ejecución sin deadlock y que la fase de operación/ticket sigue intacta. Si el test de cierre revela semántica incompatible, STOP RED_FIX, no saltar a otro dueño.

## B5 — Disposición y límites
**GO condicionado exclusivamente al segmento de adquisión/cierre de una sesión Finance9 montada** en estas tres rutas, una vez guardia del preaudit SUCCESS y READY exacto independiente. El B7 de cuarentena precedente y de cinco owners es condición satisfecha. No se admite afirmar que G1B global pasa por este solo segmento.
**NO-GO** para `FaroV5Finance9DevCutoverOwner.checkActive` y callbacks health bajo rollback/recovery, Core DEV, Household10–16, selector común, Maintenance, read-only indirectos y préstamos entre hosts. El certificado de Finance9 debe dejar visible esta frontera. No activar SQL16 ACTIVE, V2 productiva, Apply global, pagos, stock real, Auto/Noche ni campaña G15. No tocar main o V4.4.
