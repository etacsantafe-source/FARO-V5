# FARO V5 · P1 G1B1 · Retención de lease ante close incierto (primitiva DEV)
Fecha: 2026-12-02. Referencia: 76fb674581bec9bd5f800ac776088db02b41dd15. Alcance B1–B5 **diferencial** de una sola unidad; no concede por sí mismo READY ni hace host GO.

## B1 — Evidencia directa
- `FileDevRootLease.kt` ya fija root/fileKey, adquiere FileLock y expone liveness por READ y WRITE reentrantes (B7 anterior 7/7). El mapa `heldRoots` sólo retiene una identidad; un lease descartado no queda anclado al existir un cierre incierto.
- `close()` cierra el canal y libera la reserva aunque `checkIdentity()` haya marcado `compromised`; un fallo de owner tras `closeVerifiedDev()` debe impedir liberación del lock, no sólo rechazar nuevos reads.
- `FaroV5Finance9DevCutoverRuntime.close()` sigue llamando `mountedGraph?.close()` legacy y libera canal; `FaroV5Household12ActiveDevReadHost.close()` y la salud en `FaroV5V2RecoveryRuntimeHealthOwner.verify` tampoco preservan de punta a punta una cuarentena por cierre incierto. Esas rutas siguen fuera de esta unidad.
- Contrato tipado existente `StoreCloseUnverified` y cierre cinco owners B7 57/57 pueden ser la causa retenida; no duplicarlos.

## B2 — Reutilización
Extender el mismo `FileDevRootLease`, mismo `finance9-dev-root.lock`, mismo registro de raíz y gate. NO añadir otro lock, global singleton de autorización, ni tocar la selección de puntero. Reutilizar `FileDevRootLeaseLifecycleTest` 4 casos y el workflow Java21 dirigido. V4.4 no posee un lease WAL equivalente.

## B3 — Solución delimitada
Añadir a la primitiva un método DEV explícito `quarantineAfterUnverifiedClose(cause: Throwable)`, que revoca irrevocablemente liveness/admisión, conserva la causa y **ancla fuerte el propio lease en un registro privado** del mismo companion para que el FileLock no pueda liberarse por GC. Un `close()` sobre ese objeto debe rechazar sin cerrar ni liberar lock, tanto durante como después de un segundo intento. La identidad de raíz y gate se mantiene y nuevas adquisiciones cooperantes siguen rechazadas.
Orden: gate WRITE -> `identityMonitor` -> registro; sin callback externo, sin upgrade READ->WRITE, sin lock de un segundo canal. El método no intenta limpiar un grafo ni infiere que un SQLite nativo cerró. La referencia fuerte a un error tipado que conserva conexión no sustituye al futuro anclaje del host/graph.
Probar en JVM Linux: una conexión root quarantined retiene lock y registro; segundo intento mismo proceso y proceso extranjero no entra, incluido tras `close()` rechazado; API de liveness rechazada; cierre normal no afectado y reacquisición tras cierre comprobado; cuarentena idempotente no cambia causa primaria. No usar tiempos infinitos ni GC como único oráculo. Riesgo de proceso abortado: un OS lock no sobrevive a muerte del proceso; no afirmar más.

## B4 — Unidad exacta y aceptación
Unidad `S4_W05_A3_P1_G1B1_ROOT_LEASE_QUARANTINE_DEV`, tres rutas literales:
1. `v5/maintenance/src/main/kotlin/ar/com/faro/v5/maintenance/FileDevRootLease.kt`
2. `v5/maintenance/src/test/kotlin/ar/com/faro/v5/maintenance/FileDevRootLeaseLifecycleTest.kt`
3. `.github/workflows/faro-v5-s4-w05-a3-p1-g1b1-root-quarantine.yml`

Un único B6 coherente con `FARO-UNIT`, preflight de HEAD padre, test `:maintenance:test --tests ar.com.faro.v5.maintenance.FileDevRootLeaseLifecycleTest`, XML original con 7/7 (4 previos y 3 nuevos), guardia protocolar SUCCESS y B7 final. Si la suite requiere adaptar tests de identidad antiguos, revisar B5, no forzar un PASS. El workflow debe guardar artefactos originales. Verificar además que el test de liveness concurrente no incurre en deadlock.

## B5 — Disposición adversarial
**GO CONDICIONAL, sólo para la primitiva inocua sin callers nuevos y las tres rutas exactas** después de guardia documental SUCCESS, READY independiente y preflight. El cambio de estado sólo puede ocurrir por invocación explícita; ninguna ruta productiva activa lo llama en este paquete. El bloqueo en cuarentena es deliberado y requiere protocolo humano de recuperación, nunca liberación automática por timeout.
**NO-GO global** para Finance9/Core/Household, errores de health que caen a Boolean, G1B completo, G2–G5 y P2–P6. Antes de extender al host se necesitan tests que demuestren retención de graph, no segunda apertura ni rollback inadvertido, root/fileKey, dos gates y subprocess, y API35. Mantener SQL16 ACTIVE, V2 productiva, Apply, pagos, stock real, Auto/Noche OFF.
