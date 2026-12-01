# FARO V5 — W05-A3 D2B1A: delta del único owner tras C0
Fecha 2026-12-01. Baseline 98a272e257487f27f2d7be827d1897436613a4ad. Mantener la preauditoría D2B1 ya publicada; NO repetir su auditoría completa. B5 NO-GO; NO READY.
## B1
C4J1 acquire todavía abre finance9-dev-root.lock con CREATE, retiene FileChannel/FileLock raw y lo presta al Ledger para PRE. Maintenance FileSql16DevRootLeaseOwner.acquireExistingReadTreeDevOnly ya adquiere lock existente y verifica identidad, sin PRE/POST real. El Graph mantiene dependencia del BorrowedOriginalIntentScopeDev legacy.
## B2
Reutilizar owner Maintenance, único SingleProcessMaterialWriteGate, ticket/INTENT original, puntero FULL y fase; V4.4 es sólo comparación de UX.
## B3
DESCARTAR doble owner, nuevo FileLock, getters públicos de lease, callbacks arbitrarios o convertir la lectura en token CAS. ADAPTAR C4J1 al owner ya verificado sólo después del puente físico owner-bound B3C3C1 B7.
## B4
Subunidades: D2B1A adquirir/cerrar el mismo owner sin crear segundo lock; D2B1B PRE con WAL físico y operación firmemente acotada; D2B1C POST con pointer FULL/fase/fence en lectura runtime. Probar owner competidor, close/revoke, lock replacement, metadata no mutada, fail-closed, no journal transition ni recibos dobles. Cada unidad exige rutas exactas/guard/permiso/CI XML/B7 propios.
## B5
NO-GO B6 y NO-GO migración C4J1 por falta de B3C3C1 físico, historical ticket/fence completo y host no cooperativo certificado. SQL16 ACTIVE, Apply, productiva, pagos y stock real OFF.