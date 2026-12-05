# H3 · Impacto dirigido W07 → W06 · B1–B5
Base {CODE}. Sólo revalidación test-only del código W06 afectado indirectamente por W07. No repite la matriz global de veinte casos ni abre W06/W07.

## B1
El diff desde código global W06 d17dc438f59fc8592928eba9bc2b5e2afb868e7e muestra cambios en RealityStore, PinnedCore, AtomicAdmission, FinancePolicyOwner/Grant, ReviewedApply y cinco rutas Undo (authenticated session/origin/review/host/transaction), más canonical intake y pinned host de Maintenance. D2 incorporó modo para schedule y W07-D3B otro dominio para credit; D3C volvió explícito el origen W07. E original sólo repitió algunos wrappers W06; H2 en ca338a694787bdcde6e4ec050524d975652993ee verificó dispatch de workflows, no el runtime. W05 sin diff material en este paquete.
## B2
No comparar contra autoridad accidental de V4.4: V4.4 no tiene el contrato W06 de dos owners/SQL16, no cambia. Reutilizar garantías de W06 en la ruta legacy de compra+egreso, no una simulación de pagos ni los casos W07 ya certificados.
## B3
SQLite WAL/transactions upstream https://sqlite.org/lang_transaction.html y https://sqlite.org/wal.html : comprobación dirigida contra archivos y leases reales; prueba de otro proceso y restauración FBS2, no mocks como prueba central. No correr una matriz histórica indiferenciada o usar Job SUCCESS como sustituto de XML.
## B4
Única ruta exacta .github/workflows/faro-v5-w06-w07-h3-directed.yml. Casos Maintenance: Review sin policy, exclusión interproceso, pérdida Finance tardía, conflicto primer owner, crash posterior sin grants, sello durable alterado. Reality: receipt durable original, rollback por expiración de Undo y rechazo de origen falso. Generation: fuente W06 real exportada, stage autenticado, reversión pareja y originales byte a byte. Ejecutar las diez firmas exactamente, SHA exacto, XML originales 3 suites. Mantener H4 read-only, W08-B no funcional hasta su propio READY.
## B5
GO test-only. Un error de autorización/atomicidad/recuperación no se declara PASS ni obliga a reabrir matriz completa. Si falla, aísla causa y nuevo READY; V2/SQL16 productivos, pagos, stock, Auto/Noche OFF. 
