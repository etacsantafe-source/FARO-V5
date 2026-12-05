# FARO V5 · P1 G1B1 · Household11 doble host de lectura: lock root compartido
HEAD base `bef11628f69852867d42b61a04e83f68aff65662`, 2026-12-02. **B1–B5 diferencial integral, no permiso READY ni B6.**

## B1 — Evidencia comprobada en código y pruebas
- `FaroV5Household11ActiveDevReadHost.kt` y `FaroV5Household11Evidence2ActiveDevReadHost.kt` tienen dos lectores DEV aislados de SQL11. En ambos `Session` conserva `FileChannel` + `FileLock` separados y usa `finance9-dev-root.lock` sin `FileDevRootLease`; `requireLive` comprueba validez del lock del canal y `hostClosed`, pero no fileKey del inode ni registro compartido.
- `reopen` comprueba ticket/phase y, cuando hay operación previa incompleta, delega `recover()` al cutover separado; esa delegación puede mutar puntero/journal y queda **fuera de la unidad**. La sesión H11 sólo se abre tras destino COMPLETED y verifica puntero completo, ticket, fence y esquema bajo lock.
- `readPinnedReality` ejecuta preflight de stores con quiescencia, entrega la ruta Reality a un callback del adaptador DEV y revalida liveness/pointer a la salida; una excepción en callback puede representar recursos SQLite nativos todavía inciertos. No hay graph retenido dentro de esas sesiones, así que `graph.closeVerifiedDev()` NO aplica y sería incorrecto.
- Suites previas: `FaroV5Household11ActiveDevReadHostTest` 12 casos, `FaroV5Household11Evidence2ActiveDevReadHostTest` 6 casos, con revocación, wal, ABA, ticket corrupto, recuperación previa, nuevas sesiones y colisión de root.

## B2 — Reutilización y comparación
Reutilizar `FileDevRootLease` de maintenance, su gate `SingleProcessMaterialWriteGate`, liveness con fileKey y cuarentena irreversible. Reutilizar `FileBootstrapJournal`, `ActiveSqlitePreflight`, `FileActiveGenerationPointer` y datos/suites existentes. No introducir otro canal. Las piezas V4.4 no aportan una semántica de WAL/root lease equivalente al contrato actual. Los B7 ya cerrados H12/H13/H14 no se repiten.

## B3 — Diseño y riesgos
1. Mantener íntegros los estados de `OpenResult` y toda la selección/recovery previa: primero metadata y recovery existentes, luego `FileDevRootLease.acquire(root,gate)` **fuera de cualquier material READ**. Bajo ese lease revalidar ticket y puntero completos, phase/fence y abrir preflight (lectura WAL) sin segundo FileChannel. Un fallo de admisión previo a preflight libera lease sólo si no hubo exposición SQLite incierta.
2. `Session` conserva el lease y no el par channel/lock. `requireLive` exige sesión no cerrada, `hostClosed` y `rootLease.requireLive()` bajo WRITE reentrante, comprobando identidad root/lock. Los métodos `readPinnedReality` mantienen la firma pública previa. Si callback no termina correctamente, retener una cuarentena fuerte porque el caller pudo no cerrar recurso nativo. Si callback devuelve AutoCloseable vivo, este paquete NO lo instrumenta: tal responsabilidad requiere revisión de adapter/API y no se debe declarar exclusión universal todavía.
3. `Session.close()` sigue idempotente si verified, pero ahora valida el lease, lo cierra y recién entonces marca `closed`; si falla liveness/cierre, marcar cuarentena conservando la primera causa, sin release falso. Nunca soltar lease por timeout ni abrir segundo lock para probarlo. La retención sólo vale mientras el proceso siga vivo: el lock OS no sobrevive a muerte del proceso.
4. Reapertura: probar que un gate independiente no puede adquirir root mientras la sesión permanece viva y sí puede tras close bueno; reemplazar inode del lock, invalidar read y retener lease después de close fallido, sin corregir estado por restaurar la ruta. Rehusar ampliar autoridad a cutovers y host de escritura.

## B4 — Implementación y CI (un paquete)
Unidad `S4_W05_A3_P1_G1B1_H11_DUAL_READ_SHARED_LEASE_DEV`, cinco rutas exactas:
1. `v5/store/generation/src/main/kotlin/ar/com/faro/v5/generation/FaroV5Household11ActiveDevReadHost.kt`
2. `v5/store/generation/src/main/kotlin/ar/com/faro/v5/generation/FaroV5Household11Evidence2ActiveDevReadHost.kt`
3. `v5/store/generation/src/test/kotlin/ar/com/faro/v5/generation/FaroV5Household11ActiveDevReadHostTest.kt`
4. `v5/store/generation/src/test/kotlin/ar/com/faro/v5/generation/FaroV5Household11Evidence2ActiveDevReadHostTest.kt`
5. `.github/workflows/faro-v5-s4-w05-a3-p1-g1b1-h11-dual-read.yml`

Dos nuevas pruebas por host sobre live root y cambio inode, conservando 12 + 6 históricas. CI Java21 Gradle dirigida a las dos suites, XML originales **14 + 8 = 22**, failures/errors/skipped 0. Verificar preflight padre READY de cinco rutas, guardia funcional y hash ZIP/XML, B7 posterior. Preparación sólo documental hasta guard SUCCESS y permiso READY independiente.

## B5 — Dictamen adversarial
**GO CONDICIONAL sólo para los dos lectores SQL11 DEV y cinco rutas**, sujeto a guardia B1–B5 y READY y pruebas originales. Riesgo: `readPinnedReality` permite callback ajeno que podría devolver un recurso nativo sin cierre; esta unidad NO demuestra seguridad de ese uso. En error durante preflight abierto, retener lease en cuarentena antes que falsear seguridad; si el ticket es inválido antes de SQLite, liberar el lease comprobado. El cambio no certifica recuperación post-proceso, monotonicidad de cortocircuitos entre cutovers, ni a todo Household.
**NO-GO** G1B/P1 global, modificación de los cutovers SQL11, sesiones de generación/Household10–16, H15 delegado, graph V2, API35, G2–G5 y producción. SQL16 ACTIVE, V2 productiva, stock real, pagos, Apply adicional, Auto/Noche OFF.
