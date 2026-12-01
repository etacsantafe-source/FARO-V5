# FARO V5 — W05-A3 B3C3C source hash + WAL físico: B1–B5 unificado por adelantado

Argentina 2026-12-01, base `f570540ca6f79f72536207581129afb3f94b60da`. **B5 NO-GO funcional, NO READY**. Esta es la segunda tarea en cadena, deliberadamente documental.

## B1 — evidencia y dependencias reales
B3C3A B7 XML49 comprobó perfil de nombres/tamaños de cinco DB bajo owner DEV, **no hash ni SQLite**. B3C3B prepara hash target por ticket original; no equivale a hash SQL15 fuente. `FileSql16WalIntentLedger.requireBacking` exige ticket J1 real y el INTENT original, antecedente SQL15 COMPLETED, cinco DB fuente+target hashes, fase VALIDATED, selected origin, fence absent, sidecar WAL metadata. Actualmente usa `FileStorageGenerationLayout.requireStaged`, `FileGenerationReplayFence(root)`, `DurableRecordDirectory` con potencial mkdir. `FaroV5Household16Evidence2DevJournaledCutover.inspectBorrowedRootPrePointerDevOnly` abre SQL16 con `FaroV5GenerationStoreGraph` usando borrowed scope y `channel/lease` crudos de su owner legacy. D2B1 no está migrado.

## B2 — reutilizar, no duplicar
Reutilizar ticket/INTENT codec, historial completo journal bajo SDS, cinco archivos según `GenerationStoreFiles.WORKSPACE_V2`, J1 hashes originales y quiescence; con generador real de SQLite5 de store/generation no introducir dependencia inversa desde maintenance. No repetir B7 del owner ni tests WAL históricos si los archivos no se modifican.

## B3 — alternativas
A: activar `FileSql16WalIntentLedger` constructor legacy: DESCARTAR por mkdir y autoridad forjable. B: declarar PRE por hash target B3C3B: DESCARTAR, no acredita SQLite/WAL ni source hash. C: migrar C4J1 y cambiar CAS en una unidad: DESCARTAR. D: segmentar `B3C3C0` fuente+descriptor+prior COMPLETED READ_ONLY y `B3C3C1` puente de lectura WAL física con owner auténtico y scope que expira, usando generación -> maintenance: CANDIDATO.

## B4 — contrato de dos subunidades posteriores
`B3C3C0`: B1–B5 diferencial para fuente SQL15 original, revalidar hash sealed por SDS, precursor original journal COMPLETED y marcador formato; guard, READY independiente, suite adversarial con source alias/ABA/WAL, B6/B7 propios. `B3C3C1`: sólo tras C0 B7, definir puente de operación/owner que permita lector físico SQLite en generation sin exportar FileLock ni callback de mutación genérica; prohibir scope durable, carreras de host, writes, WAL con frames no admitidos y reopen sin testigo nuevo. Prueba DB5 real y XML originales de WAL/closed-host y Android en unidad posterior. Si el puente exige lambda arbitraria de lectura sin control de identidad, NO-GO y rediseñar.

## B5 — NO-GO
Sin fuente SQL15 original revalidada, WAL semántico, host certificado y puente de scope acotado no hay PRE/POST ni C4J1 migration. No reusar READY B3C3B; SQL16 ACTIVE, CAS, producción/Apply, pagos, stock y Auto/Noche OFF. Documento listo para desglosar C0/C1 tras B7 B3C3B.
