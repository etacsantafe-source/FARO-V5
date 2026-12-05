# FARO V5 · W05-A3 P1 G1B1 · Lease SQL16 DEV compartido por C4J1 e INTENT
Fecha local 2026-12-02. Base revisada `778115d869edb6a81568561587d4c180bc528691`, guardia 46809726392 SUCCESS, writer remoto RELEASED epoch 2648. Unidad `S4_W05_A3_P1_G1B1_SQL16_OWNED_BORROWED_ROOT_DEV`.

## B1 — Delta verificado
- v5/maintenance/src/main/kotlin/ar/com/faro/v5/maintenance/FileSql16WalIntentLedger.kt blob `27eda54f71aa8b465fd7aa937af4ed4400b9fd77`: `observeCanonicalWithBorrowedRootLeaseDevOnly` recibe channel y FileLock. Pese al comentario, abre un segundo canal al lock de raíz y llama `tryLock` para demostrar superposición. Superposición confirma otra ocupación en la JVM, sin vincularla al canal suministrado. Los métodos de INTENT también adquieren y cierran su canal por separado.
- v5/store/generation/src/main/kotlin/ar/com/faro/v5/generation/FaroV5Household16Evidence2DevJournaledCutover.kt blob `54a708b51616d2744ae121b65c0e563da8b7e74d`: único caller funcional del préstamo raw, que ya toma el mismo lock antes de construir journal y mantiene quiescence durante PRE. Los otros dos callers directos son tests en la suite de PRE. La clase conserva el alcance VALIDATED y POST observado.
- El inventario del mapa se amplía con cutovers Household11/12/13/14/15/16 y sus autorizadores. Abarcar todos los openers, sus regresiones y los workflows activados excede el límite de veinte rutas en un solo commit. Las entradas que aún usan canal propio continúan fuera de la garantía de este paquete.
- Los workflows legacy C4J1 y S0B1C2C disparan por la ruta C4J1 y exigen su propio READY aunque cambie otra unidad. S0B1C2B, S0B0, S0B1A y el test de ticket INTENT read-only ya condicionan por FARO-UNIT.

## B2 — Reutilización
Referenciar B2 integral G1B (blob `3c4858cae1413c3f60b66f47d0cc06e05343521a`) y el mapa Turbo (blob `e4263d437323bbc6d33aef9d0256150502736f71`). V4.4 aporta UX y carece de un contrato WAL de cinco stores aplicable. Preservar el lock `finance9-dev-root.lock`, el gate, el PRE scoped, el full pointer y todas las validaciones originales de ticket/INTENT/WAL. Conservar los certificados G1A, G1B0 y C1C1C1.

## B3 — Selección
Usar una instancia final con constructor privado y creación mediante adquisición validada. Conservar un solo FileChannel por lock cooperante en la JVM y rechazar ocupación en el registro local antes de abrir un segundo canal. Java 21 FileLock documenta que cerrar cualquier canal de un archivo puede liberar los locks JVM de ese archivo según plataforma (https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/nio/channels/FileLock.html). Descartar el canal sonda, el par FileChannel/FileLock raw, un booleano como credencial y un lock nuevo. La evidencia por pathname es un chequeo en puntos definidos y no atestación de un descriptor frente a sustitución adversarial entre syscalls. El observador FileSql16DevRootLeaseOwner conserva su interfaz inerte en esta unidad.

## B4 — Rutas exactas y contrato
1. `v5/maintenance/src/main/kotlin/ar/com/faro/v5/maintenance/FileDevRootLease.kt`
2. `v5/maintenance/src/main/kotlin/ar/com/faro/v5/maintenance/FileSql16WalIntentLedger.kt`
3. `v5/store/generation/src/main/kotlin/ar/com/faro/v5/generation/FaroV5Household16Evidence2DevJournaledCutover.kt`
4. `v5/store/generation/src/test/kotlin/ar/com/faro/v5/generation/FaroV5Household16BorrowedRootPrePointerWitnessTest.kt`
5. `.github/workflows/faro-v5-s4-w05-a3a1c4j1-sql16-ticket-validated.yml`
6. `.github/workflows/faro-v5-s4-w05-a3a1c4j2s0b1c2c-post-pointer-runtime.yml`
7. `.github/workflows/faro-v5-s4-w05-a3-p1-g1b1-sql16-owned-borrowed.yml`

- Lease común de bajo nivel, en maintenance porque generation ya depende de ese módulo. Abrir sobre la raíz canónica existente. Validar identidad básica del directorio y lock regular vacío con un solo enlace; leer identidad antes/después de abrir cuando el lock ya existe. Crear por CREATE_NEW cuando falte y comprobar su identidad tras adquirir. Fallar cerrado si la plataforma carece de metadata exigida. Reservar ruta e identidad local antes de abrir un segundo descriptor en los callers migrados, revertir reserva al fallar y liberarla al cerrar. Conservar el fail-closed tras detectar sustitución. El lock debe estar vivo antes de journal, bootstrap o SQLite de la ruta migrada.
- C4J1 y el ledger standalone son propietarios separados del mismo recurso. C4J1 pasa exclusivamente el lease adquirido al método de observación. El ledger prestado valida raíz/gate/liveness, usa un scope efímero bajo quiescence, y jamás cierra o readquiere el lease. La semántica de foreground, journal y scope sigue vigente. La instancia borrowed no se expone ni adquiere autoridad de escritura.
- Ajustar sólo por FARO-UNIT los dos jobs históricos que darían rojo falso. CI nueva: ejecutar suite PRE adaptada y los casos de regresión C4J1, POST e INTENT afectados. Conservar XML JUnit originales y contar casos nuevos por separado. Verificar revocación al devolver callback, gate/raíz ajenos, denegación real antes de journal con propietario activo y durante préstamo, cierre y reapertura tras fallo. La suite histórica que usaba reflexión sobre channel se adapta con un lease real de raíz y la negativa usa lease real de raíz distinta. Sin Android ni APK nuevos en este paquete JVM; Android API35 se exige para el paquete de openers Android.

## B5 — Decisión acotada
**GO acotado para unificar adquisición y préstamo del par C4J1/INTENT en DEV**, sujeto a guardia documental SUCCESS y permiso READY exacto en commit independiente, con B7 de G1B0 conservado. **G1B1 global y P1 siguen abiertos.** La exclusión transversal aún requiere migración de los demás openers, incluidas las rutas Core DEV, selección/health/staged, Household y el observador, y comprobar su lifetime común. Sin pointer CAS, cambios de fases ni activación SQL16. Si el contrato exige mover otro caller, auditar ese delta y actualizar el permiso antes de B6.

### Preparación independiente P1 G2–G4 y P2
- G2 debe ligar la época al lease vivo dentro del mismo callback, además del full pointer y la operación. Revalidar al salir, incluso si el callback devuelve éxito. Una secuencia persistida en JSON o un epoch remoto no establece identidad de sesión.
- G3 debe enumerar por store cinco DB y presencia independiente de WAL y SHM. El manifiesto debe tolerar cinco a quince entradas según presencia y excluir condiciones incompletas conforme al contrato SQLite. Los diez del mapa son una configuración posible, no cardinalidad del formato. Inspeccionar/validar SQLite en copia separada con sus sidecars; la fuente sólo se abre vía descriptores después de G1/G2.
- G4 agrupa la matriz de aceptación por efecto observable y conserva los XML históricos separados. Validar WAL-only en destino, reapertura tras cierre, divergencia final del full pointer y ausencia de mutación de la fuente en denegaciones. G5 exige B7 originales de G1–G4.
- P2 conserva S1A PASS scoped (CI 46331469346, XML56). S1B mantiene pendiente CAS de full pointer con autoridad física; J1 VALIDATED y las observaciones de tickets/INTENT no permiten S1C–S1E ni escritura al pointer. SQL16 ACTIVE, V2 productiva, pagos, stock real y Auto/Noche OFF.

B6/B7 de esta unidad pendientes. Pruebas funcionales nuevas ejecutadas 0.
