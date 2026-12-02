# FARO V5 · P1 G1B1 · Household14 REALITY-only DEV shared lease
Baseline `754b3a3d2debbacd9c04d23bac605e1a6a584e00`, 2026-12-02. **B1–B5 diferencial únicamente; documento no emite READY, B6 ni B7.**

## B1 — Investigación directa de límites
- `FaroV5Household14ActiveDevReadHost.kt` es un lector aislado SQL14 de **RealityStore únicamente**, no un grafo de cinco owners. Abre el mismo `finance9-dev-root.lock` vía `FileChannel.open(CREATE, WRITE)` y `tryLock` dentro de `gate.withMaterialWrite`, comprueba nlink pero no la identidad de root/lock. `close()` llama `reality.close()` y luego `channel.close()` incondicional en finally.
- El callback `live` valida admisión humana y `hasCompletedSelection(root,selected)`, pero sólo comprueba `lock.isValid`; la sustitución de inode no revoca directamente ese callback.
- `RealityStore.close()` está respaldado por `trackBundledResources()` y emite `StoreCloseUnverified` en error nativo; no sustituir esto por el cierre del grafo. El preflight `requireActiveHousehold14ReadProfile` y la ruta constructor `RealityStore(... householdActive14DevReadOnly=live)` requieren el lease durante la apertura.
- `FaroV5Household14ActiveDevReadHostTest` tiene cinco casos históricos: lectura por principal y sin bytes modificados, WAL, ticket incompleto, revocación/ocupación y ABA. Los B7 anteriores Core/Finance9 y H12/H13 se preservan, no se reejecutan como nueva certificación.

## B2 — Reutilizar
El único `FileDevRootLease` y `SingleProcessMaterialWriteGate` implementados en maintenance, ya certificados con identity/fileKey y cuarentena fuerte. Mantener la lógica de proyección de stock y el puerto de admisión, sin APIs nuevas, sin segundo canal, sin aplicar `graph.closeVerifiedDev()` a un Reality-only. No importar V4.4: sin equivalente WAL.

## B3 — Diseño acotado
Adquirir `FileDevRootLease.acquire(root, concreteGate)` **fuera de READ** tras comprobar identidad básica de principal/admisión; revalidar bajo `gate.withMaterialWrite` con `rootLease.requireLiveForMaterialAdmission()`. Para gate distinto de `SingleProcessMaterialWriteGate`, rechazar antes de SQLite. Retener el lease durante toda la vida del único RealityStore; actualizar `live` para verificar root/fileKey en cada lectura. Cerrar primero `RealityStore.close()` rastreado, luego `rootLease.requireLive()` y `rootLease.close()`; si cierre incierto/identidad falla, cuarentena irreversible con la causa. `close()` idempotente tras éxito, rechaza nuevos reads.
Durante apertura, distinguir fallo temprano sin SQLite de fallo después de comenzar `RealityStore(...)`: en apertura parcial incierta retener lease (no prometer reconstrucción). Evitar deadlock por ascenso READ→WRITE y no declarar que el lock advisory bloquea un writer externo no cooperante.

## B4 — Rutas y criterios
Unidad `S4_W05_A3_P1_G1B1_H14_REALITY_SHARED_LEASE_DEV`; 3 rutas exactas:
1. `v5/store/generation/src/main/kotlin/ar/com/faro/v5/generation/FaroV5Household14ActiveDevReadHost.kt`
2. `v5/store/generation/src/test/kotlin/ar/com/faro/v5/generation/FaroV5Household14ActiveDevReadHostTest.kt`
3. `.github/workflows/faro-v5-s4-w05-a3-p1-g1b1-h14-reality-lease.yml`
Agregar dos casos (gate independiente denegado con host vivo y reapertura luego de close correcto; reemplazo inode→lectura negada, close quarantined, imposibilidad de adquirir aun restaurado) y conservar cinco históricas. CI dirigida `:store:generation:test --tests ar.com.faro.v5.generation.FaroV5Household14ActiveDevReadHostTest`; **7/7** XML originales tras B6, cero failures/errors/skipped. Guardia documental, READY independiente/preflight, writer CAS y artefacto original obligatorios.

## B5 — Auditoría adversarial
**GO condicional sólo a tres rutas del lector Reality14 DEV** tras guardia SUCCESS/READY. NO-GO para asumir `closeVerifiedDev` del grafo (no hay cinco owners en esta sesión), transferir lease a Household15 o cutover, activar SQL16 ACTIVE, V2 productiva, stock real, pagos, Apply, Auto/Noche o API35. La prueba de un gate independiente no reemplaza subprocesos adversariales; H11/H15, Household sessions/cutovers, selector V2 y G2–G5 todavía pendientes, por tanto P1 NO-GO.
