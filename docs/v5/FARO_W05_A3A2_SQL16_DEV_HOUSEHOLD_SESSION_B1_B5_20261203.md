# W05-A3A2 · Sesión Household vinculada a SQL16 DEV
Unidad `S4_W05_A3A2_SQL16_DEV_HOUSEHOLD_SESSION`. Base `bf75d9ba31114440a428aea83ca4a9b6696d1fe5`, guardia 47180380946 SUCCESS; writer RELEASED 2907, permiso BLOCKED.

## B1 — Evidencia
El pin obtuvo B7 9/9 (CI 47179816338; FARO_W05_A3A2_SQL16_DEV_TARGET_PIN_B7_20261203.md). Autentica el destino pero todavía no entrega custodia de conexiones. El lector de P2 exige el host cerrado y no sirve como autoridad para un host abierto. El nuevo ámbito debe permitir abrir las cinco SQLite reales y leer la proyección Household ligada a la generación seleccionada, cerrar recursos y no exportar capacidad activa. El primer recibo de negocio aún no existe.

## B2 — Comparación y activos
Reusar la matriz V4.4→V5 y el contrato A3A2 de 2026-11-28 (B2). V4.4 no contiene este protocolo de operación/puntero e inodos SQL16; no tocarla. Reusar el gate reentrante, FileDevRootLease.withBorrowed y cuarentena, verificación exacta materialTargetPin, validadores SQLite G3 y la proyección WAL-aware RealityHousehold16KitchenRowsPort. A3A2 mutable conserva el contrato de AtomicApply y no deriva autorización de este scope.

## B3 — Alternativas
Descartar un segundo FileLock, booleanos que sustituyan la fase/pin, abrir la base con CREATE, montar el perfil SQL15 o exportar manejadores. Adoptar una única sección exclusiva síncrona del owner, con un scope no transferible de lectura. El owner valida la fase y el digest externo antes y después de la lectura; durante la custodia verifica identidad sin heurística de host cerrado. El uso exclusivo evita elevar read lock a write lock. Sin bibliotecas nuevas.

## B4 — Contrato y rutas
El owner comienza con el host cerrado y volviendo a validar la expectativa externa sin publicar pin. Mantiene el mismo lock y el lado exclusivo durante toda la custodia, desactiva las operaciones de mantenimiento desde el callback, no libera el lock desde ningún alias y verifica que el scope muera antes de salir. Abrir cinco bases existentes en READONLY/NOFOLLOW, versión/quick_check/FK, y exponer sólo la proyección de Cocina. Cerrar en orden inverso incluso si el callback, el último open o el cierre parcial falla. Si el cierre queda incierto, conservar cuarentena; adjuntar error de cierre sin ocultar la causa primaria. Garantía Linux/JVM para procesos cooperativos, no para procesos que ignoran el lock, ni Android/producción.
- `v5/maintenance/src/main/kotlin/ar/com/faro/v5/maintenance/FileSql16DevRootLeaseOwner.kt`
- `v5/maintenance/src/main/kotlin/ar/com/faro/v5/maintenance/Sql16DevPinnedHouseholdSession.kt`
- `v5/maintenance/src/test/kotlin/ar/com/faro/v5/maintenance/Sql16DevOwnerOperationPhaseBindingT2Test.kt`
- `.github/workflows/faro-v5-w05-a3a2-household-session.yml`

## B5 — Disposición
GO acotado a custodia y lectura DEV. Casos: lectura real de cinco DBs y Cocina, reingreso/cierre desde callback rechazados, scope vencido y uso desde otro hilo rechazados, Android fuera de alcance, permiso de primer recibo pendiente. Validar falta de pin de confianza, revocación e inodos reemplazados con cierre y raíces originales estables. Probar exclusión interproceso con el lock heredado del owner o reutilizar la prueba original y añadir regresión de segundo owner en la ventana nueva. Probar cierre parcial con SQLite real y demostrar que los recursos cerrados no dejan la raíz tomada. Si no se distingue el fallo de cierre del fallo de lectura, retener la raíz; jamás devolver un resultado exitoso ante incertidumbre. No READY en este documento. SQL16/V2 productivos, pagos, stock real, Apply ampliado y Auto/Noche OFF. El perfil que pueda emitir y recuperar un COMMITTED exige unidad posterior porque abre SQLite READWRITE, tiene un ciclo de transacción distinto y cambia la autoridad.
