# W06-3E0 · Base durable de Undo, exclusiva del stage DEV
Base 87c9e5a7a29992e2697adf353c499d6994e7d3c4, T16 W06-3D B7 con XML original. No activa otro perfil ni vuelve a abrir W05/P2.

## B1
No se puede deshacer un COMMIT ya durable con ROLLBACK. SQL16 Household12 rechaza FK entrante nueva; Finance ordinario sólo INCOME/EXPENSE y el grant original sólo ENTRY_RECORD. FBS2v13 no incluye reversas. Cambiar SQL16 en sitio o escribir un ingreso para "compensar" el gasto es NO-GO. Implementar primero soporte físico con marcador de formato distinto, exclusivamente en copia DEV inactiva; no alta de runtime ni cambio al puntero. El host y el formato autenticado tienen dependencias separadas. El T17 sólo cierra con ambas autoridades independientes runtime y pruebas finales.

## B2
Preservar semántica histórica de Undo de V4.4 y el append-only verificable de Kitchen16, sin copiar ni reutilizar operación/grant de Cocina. W06-2B1 demuestra una SQLite, dos efectos y receipt único; esa barrera aplica a la reversa nueva, no dos Apply de compensación. Reusar migraciones SQLite16 reales del fixture y su COMMIT original.

## B3
USAR llaves foráneas diferidas del SQLite real para impedir COMMIT si falta un dueño, más identidad original y Undo únicas: https://www.sqlite.org/foreignkeys.html. USAR user_version nuevo sólo para stage DEV aislado para que binarios SQL16 exactos fallen cerrado: https://www.sqlite.org/pragma.html#pragma_user_version. DESCARTAR dos transacciones compensadas (un fallo crea efecto unilateral), reescribir/borrar las filas originales, o esconder extensión a SQL16 que el backup histórico podría omitir. Una compensación de negocio tras commit es un evento nuevo, no rollback con efecto retroactivo: https://learn.microsoft.com/en-us/azure/architecture/patterns/compensating-transaction. No se modifica formato v13 ni UI.

## B4
Rutas exactas (3):
- v5/store/reality/src/main/kotlin/ar/com/faro/v5/store/reality/RealityW06DevUndoLedgerSchema.kt
- v5/store/reality/src/test/kotlin/ar/com/faro/v5/store/reality/RealityW06Sql16AtomicCoreTest.kt
- .github/workflows/faro-v5-w06-dev-undo-ledger.yml
DDL interno, sin consumidores shipping; aplicar sólo sobre conexión SQLite DEV exigida como inactiva y exclusiva por caller controlado, user_version 16 exacto, WAL, FK ON, ver schema Kitchen vigente y FK check antes/después, en una transacción. Marcar version 17 solamente en fixture/stage de este paquete. Bundle con receipt original y receipt Undo distintos, únicos, FKs a receipt; reversa Household referenciada a compra, reversa Finance a entry/account, y vínculo diferido con ambas filas exactas. Identidad única en cada lado. Triggers append-only sobre las tres tablas, rechazar receipt original no COMMITTED, rechazo stock recibido y monto/moneda/account que no coinciden con EXPENSE original. No ejecutar negocio, no hacer disponible al runtime ni legacy restore; no tocar los originales.

## B5
GO sólo para base física y tres pruebas dirigidas con el SQLite real: migrar copia sin perder el COMMIT original, un bundle completo append-only preserva sus dos filas originales y un receipt de corrección distinto; commit incompleto se revierte incluyendo receipt de corrección; rechazar receipt/proyección inválida, monto incorrecto y segundo Undo, y comprobar operabilidad anterior sólo en SQL16 original (SQL16 exacto rechaza la copia version 17). Si falla guardia/CI no declarar B7. Esta unidad no acredita autorización runtime, Review, balance corregido, host Undo, ni restores v17; esas dependencias son STOP antes de activar el perfil. User_version 17 de prueba no es lanzamiento SQL17, ni modifica SQL16 productivo. W07 BLOCKED.
