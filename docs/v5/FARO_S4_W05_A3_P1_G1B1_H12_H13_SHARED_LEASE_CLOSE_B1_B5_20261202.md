# FARO V5 — P1 G1B1 — Household12/13 DEV read-host shared lease + verified close
Fecha: 2026-12-02. HEAD preauditoría `3710f451eda798497832b657859403bd0c72aca7`. **B1–B5 diferencial acotado; no READY, B6 ni B7 por este documento.** Fuente: `docs/v5/FARO_S4_W05_A3_P1_G1B1_HOST_LEASE_CLOSE_DELTA_20261202.md` y certificación Core DEV `docs/v5/FARO_S4_W05_A3_P1_G1B1_CORE_DEV_SHARED_LEASE_CLOSE_B7_PASS_20261202.md`.

## B1 — Evidencia y frontera exacta
- `FaroV5Household12ActiveDevReadHost.reopen` y `FaroV5Household13ActiveDevReadHost.reopen` ejecutan `gate.withMaterialWrite`, abren `finance9-dev-root.lock` con `FileChannel.open(CREATE, WRITE)`, luego `tryLock`. Éste es un **READ→WRITE upgrade peligroso** si se inserta `FileDevRootLease.acquire` dentro de la región existente. El token de `FileLock` por sí solo no registra identidad inmutable/fileKey ni cuarentena.
- Ambos lectores retienen un `FaroV5GenerationStoreGraph` de cinco stores. Sus `close()` invocan `graph.close()` legacy y `channel.close()` en finally, aunque un propietario no cierre físicamente: pueden liberar el lease falso. Los callbacks `readPurchaseReceipts/readHistory` consultan solamente `ownerAdmission` y puntero + `lock.isValid`, no verifican identidad de lock/root.
- Suites originales `FaroV5Household12ActiveDevGraphTest` (8 tests) y `FaroV5Household13ActiveDevReadHostTest` (6 tests) cubren WAL, selección exacta, revocación, alias de DB, exclusión local y reapertura. No repetir otros B7.
- `FileDevRootLease` en maintenance implementa identidad root/fileKey, registro compartido, liveness READ, cuarentena fuerte ante close no verificado; probados aparte en G1B1. `FaroV5GenerationStoreGraph.closeVerifiedDev()` exige cinco owners y falla con `StoreCloseUnverified`.

## B2 — Comparación y reutilización
Reutilizar el MISMO `FileDevRootLease`, `SingleProcessMaterialWriteGate`, `StoreCloseUnverified` y `closeVerifiedDev()` ya certificados; ni nuevos locks ni otra autoridad. V4.4 no tiene contrato equivalente de cinco SQLite WAL. Conservar firma externa `MaterialWriteGate` si no se puede demostrar que todos los callers pasan el gate concreto; validar `SingleProcessMaterialWriteGate` al inicio antes de tocar SQLite para negar un gate incompatible de modo controlado. Mantener propiedades de lectura READ_ONLY, selección full pointer y permisos existentes.

## B3 — Integración y riesgos
- **Adquisición antes de entrar en READ:** validar admisión básica, tomar `FileDevRootLease.acquire(root, concreteGate)` en WRITE; luego hacer chequeos/graph open bajo `gate.withMaterialWrite`. Liveness reentrante dentro de READ con `requireLiveForMaterialAdmission()`, sin ascenso. Conservar comprobaciones de stage/format/pointer y gate propio de cada método.
- Owner de lease dura tanto como el grafo vivo. En `close()` ejecutar `graph.closeVerifiedDev()` antes de `lease.close()`; si falla la verificación o liveness, marcar cuarentena fuerte y no permitir nueva apertura bajo el mismo root. Idempotencia de close tras éxito; nunca suprimir la causa principal. En fallo temprano antes de montar graph, cerrar el lease; durante apertura con posible SQLite, conservar la incertidumbre en vez de proclamar cierre exitoso. Ni timeout que suelte lock ni recuperación automática.
- Para lecturas, si `requireLiveForMaterialAdmission()` falla, ocultar resultado (tal como el contrato previo retornaba null) y hacer que el siguiente close, bajo WRITE, retenga cuarentena cuando corresponda. No devolver graph/binder/Apply ni delegar a un segundo lease.
- Riesgo conocido: openers de generación no tienen todavía un contrato de close verificado completo cuando fallan a mitad de open; no afirmar G1B global por pasar este paquete. Excluir de este alcance H11, H14 (Reality-only), H15 delegado, sessions Household10/12–16, maintenance/cutover y selector común.

## B4 — Paquete integral acotado
Unidad `S4_W05_A3_P1_G1B1_H12_H13_SHARED_READ_CLOSE_DEV`. Cinco rutas literales:
1. `v5/store/generation/src/main/kotlin/ar/com/faro/v5/generation/FaroV5Household12ActiveDevReadHost.kt`
2. `v5/store/generation/src/main/kotlin/ar/com/faro/v5/generation/FaroV5Household13ActiveDevReadHost.kt`
3. `v5/store/generation/src/test/kotlin/ar/com/faro/v5/generation/FaroV5Household12ActiveDevGraphTest.kt`
4. `v5/store/generation/src/test/kotlin/ar/com/faro/v5/generation/FaroV5Household13ActiveDevReadHostTest.kt`
5. `.github/workflows/faro-v5-s4-w05-a3-p1-g1b1-h12-h13-shared-close.yml`

Pruebas funcionales nuevas: que un segundo gate/owner no entre durante host vivo, y que sustituir inode de lock en sesión viva rechace lectura, impida liberación insegura y bloquee reapertura incluso tras restauración; verificar el mismo comportamiento en H12 y H13. No contar pruebas sintéticas como interproceso si no usan subprocess. Ejecutar suites completas dirigidas Java21 y comprobar XML originales: 10/10 H12 y 8/8 H13 (si se incorporan exactamente dos pruebas nuevas a cada uno); 0 failure/error/skipped. Guard READY y preflight sobre HEAD padre; B6 con FARO-UNIT, soltar writer antes de CI, B7 y checksum original del artefacto.

## B5 — Dictamen diferencial adversarial
**GO CONDICIONAL solamente para cinco rutas exactas de dos lectores DEV**, después de guardia de este documento y permiso READY separado. Si el gate concreto no es utilizable, cambiar alcance/preauditar de nuevo; no "arreglar" con un READ→WRITE upgrade. Si la apertura parcial no dispone de un owner retornado, retener el lease ante incertidumbre, incluso sacrificando la reapertura DEV hasta revisión humana. Un fallo de identidad de lock es terminal para ese lease. No activar G1B global, G2–G5, SQL16 ACTIVE, V2 productiva, Apply general, pagos, stock real, Auto/Noche o Android físico. **NO-GO** para claimed exclusion de todos los callers y NO-GO API35 hasta cubrir Core+Household y runtime en CI separada.
