# FARO V5 — Work Turbo · W05-A2E0 SQL15 reserva/liberación · B6/B7
Fecha 2026-11-28, Argentina. Exclusivamente DEV aislado.
Repo `etacsantafe-source/FARO-V5`. Rama `work/s3-night-20261102`.
Permiso `docs/v5/FARO_PROTOCOL_WORK_PERMIT.json` **READY exact6**, commit `09b9df0df9d27b35c48d1648c1cb2481aa52e61f`. Guardia de permiso [46179862880](https://github.com/etacsantafe-source/FARO-V5/actions/runs/46179862880): **SUCCESS** sobre SHA exacto, incluida etapa de preflight READY. Writer liberado época **2223** tras publicar permiso. Recuperar HEAD/puntero/lock nuevamente antes de tocar archivos.

## Recuperación obligatoria
Leer `AGENTS.md`, `docs/v5/FARO_CONTINUITY_POINTER.json`, `docs/v5/FARO_PROTOCOL_WORK_PERMIT.json`, `docs/v5/FARO_V2_PROTOCOL_RESTITUTION_AND_RETRO_AUDIT_20261104.md` y los documentos de la unidad:
- `docs/v5/FARO_S4_W05_A2E0_SQL15_RESERVATION_CONTINUITY_B1_B5_20261128.md` — blob `af236fe0e064157591bf22a5459d4201d9f8400c`, guard B1–B5 46179422405 SUCCESS y checkpoint guard 46179450419 SUCCESS.
- `docs/v5/FARO_S4_W05_A2E_B5_SQL15_RESERVATION_CONTINUITY_GAP_20261128.md` — hallazgo raíz, no usar RELEASE de fixture como prueba de Apply real.
- `docs/v5/FARO_S4_W05_A2E_GLOBAL_INVENTORY_DEV_ACCEPTANCE_B1_B5_20261128.md` — A2E global posterior, no ejecutar antes de A2E0 B7.

**NO repetir B1–B5 A2E0**; los guardias están verificados. **NO repetir A1, A2A, A2B 9/9, A2C 91/91 ni A2D 62/62**, salvo regresiones justificadas en CI del SHA de B6. A2E global conserva su propio B6/B7.

## B6 · seis rutas exactas, ninguna más
1. `v5/store/reality/src/main/kotlin/ar/com/faro/v5/store/reality/RealityHousehold15ReservationApplyPort.kt` — escritor exclusivo de RESERVE/RELEASE DEV en SQL15. Usar snapshot `RealityHousehold15ConsumptionRowsPort.captureConnection(db)`, saldo físico real y `reserved` consistente; para nueva revisión tomar **máximo global** entre recibos, compensaciones, reservas, consumos y Undo. Rechazar colisiones de `intentKey`/`eventId` y revisión también entre tablas. Insertar en ledger de reserva existente y validar readback completo, sin transaction propia fuera de `RealityStore`. Reutilizar `HouseholdStockReservationDevAdmission` y contratos vigentes; no nuevo catálogo.
2. `v5/store/reality/src/main/kotlin/ar/com/faro/v5/store/reality/RealityStore.kt` — bandera distinta `householdStockReservation15WritableDev`, nunca habilitar la de SQL14 para SQL15; apertura writable únicamente con fence SQL15 auténtico y lease, `AtomicApplyTransactionPort` único, verificaciones antes/después del Apply.
3. `v5/store/generation/src/main/kotlin/ar/com/faro/v5/generation/FaroV5GenerationStoreGraph.kt` — sesión DEV de reserva SQL15 exclusivamente, lease root/guard/ACL, pointer FULL, `hasCompletedSelection` del cutover real SQL15, `requireStrictV2StoreSchemas` y planVerifier existente. Incluir flag en `openValidatedV2Internal`. No exponer writer del consumo o Undo por herencia.
4. `v5/app/src/main/kotlin/ar/com/faro/v5/app/S4W05StockReservation15DevApplyHost.kt` — host DEV Review→Confirm→Apply y recibo/reconcile para `stock.reserve`/`stock.release` sobre la sesión SQL15 autorizada. Reutilizar patrón A2B1B1 sin copiar autoridad ni mezclar generaciones. Sin montaje shipping ni Android externo.
5. `v5/app/src/test/kotlin/ar/com/faro/v5/app/S4W05StockReservation15DevApplyHostTest.kt` — positivos y negativos bajo SQL15 ACTIVE real tras cutover SQL14→SQL15; reserva original2, consumo1 no reservado, Undo1, RELEASE2 posterior y RESERVE/RELEASE nuevo; readback directo y luego reabrir SQL15; receipts COMMITTED, CAS, recuperación y sin doble Apply. Distinguir fixtures de datos iniciales del cutover genuino. Negativas: ACL, foreground, principal, SKU+unit, stale revision, pointer ABA, root lease, oversubscription, doble tap y release excesivo.
6. `.github/workflows/faro-v5-s4-w05-a2e0-sql15-reservation.yml` — workflow dedicado Java21 + SDK/Gradle, suites JVM de nuevo host y regresiones acotadas SQL14/SQL15, APK V2CoreDev aislada si hay soporte existente, Android API35 si pertinente; validar XML originales, casos únicos, 0 failures/errors/skips, paquete/permissions, artefactos hashes. Exact paths en trigger.

**No requiere SQL16, FBS2v13, nuevas tablas ni permisos de catálogo.** Fuente SQL14 reservation DDL se verifica bajo SQL15 mediante `RealityHousehold14ReservationRowsPort.captureConnectionOnFifteen`; validador SQL15 ordena deltas por revisión y conserva `0 <= reserved <= physical`. `RealityStore` y Graph hoy bloquean la mutación SQL15 de reservas; habilitar SOLO la nueva admisión DEV, nunca bypass.

Si cualquier dependencia requiere una séptima ruta o cambia el contrato del validador/schema, **STOP**; auditar delta B1–B5/guardia y publicar **permiso nuevo** antes de código. No usar wildcard ni añadir rutas silenciosamente.

## Protocolo B6 obligatorio
1. Verificar SHA de HEAD, lock GLOBAL CAS, permiso READY y guardia 46179862880 SUCCESS. Adquirir writer contra HEAD exacto; preflight **todas** las rutas efectivamente modificadas contra HEAD de autorización.
2. Publicar cambios de código bajo **un commit funcional atómico**, mensaje que incluya línea `FARO-UNIT:S4_W05_A2E0_SQL15_RESERVATION_CONTINUITY_DEV`. No mezclar permiso en el commit funcional. No publicar commits funcionales múltiples antes de una disposición B7; si RED_FIX, documentarlo y recertificar guard/permiso para la misma unidad.
3. Liberar writer durante CI. Confirmar guardia de código y CI por SHA, logs de fallo y XML/artefacto originales; RUNNING no equivale a PASS.
4. B7 independiente: verificar `RealityStore` no concede permiso a consumo/Undo, writer único, resultados de tests, Android, APK DEV, regressiones y diffs solo scope exacto; documentar evidencia B7 PASS o RED_FIX específico. Consumir permiso BLOCKED, checkpoint durable, writer RELEASED y guardia final SUCCESS.
5. **Después de A2E0 B7**, revalidar preauditoría A2E global exact2 y emitir nuevo READY independiente. Correr A2E global de inventario solo si la continuidad SQL15 quedó demostrada.

## Límites
V2 productiva, stock real, pagos, Auto/Noche, red y APIs pagas **OFF**. Moto G15 **NOT_RUN**. No main, V4.4, S2 ni datos reales. No activar Apply/pagos productivos por aprobación B6 DEV.

**Salida de este handoff:** paquete listo para ejecución supervisada Work B6/B7; la publicación documental no constituye código ejecutado ni B7.
