# W06-3E4C · Undo integral sobre etapa autenticada: origen, Review, dos owners y proyección
Base funcional 89f96494c043d3ee2c99caf46960c283a0ac7e2d, B7 de stage autenticado 3E4B incluido en este checkpoint. No habilita producción ni W07.

## B1
W06-3E4B entrega cinco stores canónicos restaurados por FAROBAK2/FBS2v13 en copia v17, cierre y READY aislado con digest del archive+pin. El receipt original W06 es real y su Workspace puede seguir APPLYING por el crash previo. 3E3C recuperó recibo de Undo en fixture, 3E3D hizo halt físico y 3E4A probó grants nuevos e independientes. Hay que componer esos puertos sobre la etapa auténtica; no promover la Stage ni inventar una Review COMMITTED porque exista un backup.

## B2
Reusar patrón V4.4 de observar efectos originados por un receipt exacto y corregir con Review nueva; no tocar V4.4. Usar el puerto TrustedConversationApplyReviewPort.load/advance y TrustedCommittedConversationPlanReadPort para la confirmación original, el lector de sello W06 v2, ReadySeal de 3E4B, scopes del owner actual y el ejecutor y recuperador ya auditados. No repetir casos certificados de cutover ni dos Apply.

## B3
Descartar construir autorización a partir de APPLYING o de campos Workspace no verificados, reutilizar contextos originales, o convertir reversa financiera en ingreso o modificar stock. Elegir: prueba histórica del mismo COMMITTED original (sqlite + plan + ambas filas y sello), ObservedCommitted sólo en copia, Review canónica nueva, grants independientes y una operación material atómica. Leer proyecciones escritas por la reversa en la misma copia (compra anulada, gasto revertido con vínculo y monto, sin eliminar ni duplicar el historial). No interpretar el resultado como movimiento bancario ni modificar bases v16 originales.

## B4
Rutas exactas:
- v5/kernel/contracts/src/main/kotlin/ar/com/faro/v5/maintenance/FileDevRootLease.kt
- v5/store/reality/src/main/kotlin/ar/com/faro/v5/store/reality/RealityW06DevUndoAuthenticatedSession.kt
- v5/store/generation/src/main/kotlin/ar/com/faro/v5/generation/FaroV5W06DevUndoStaging.kt
- v5/store/generation/src/test/kotlin/ar/com/faro/v5/generation/FaroV5Household16V13StagedReplayTest.kt
- .github/workflows/faro-v5-w06-dev-undo-full-stage.yml

La entrada operativa se limita a DEV y debe comprobar el marcador READY con digest esperado y el mismo testigo físico. Los scopes de owners se componen fuera del UI y no se derivan del receipt histórico. Workspace nuevo por CAS exacto; si falta el recibo comprobable original, no se crea Review ni PREPARED. La fuente y restore v16 quedan intactos. Ningún export v13 de reversas está habilitado.

## B5
Exigir aceptación real del encadenamiento en los cinco stores canónicos: restaurar COMMIT original v2, verificar y reflejar su receipt histórico sin una escritura Reality nueva, preparar/aprobar una Review nueva, exigir dos grants vivos, ejecutar Undo y presentar ambos efectos enlazados con un único receipt. La negativa conserva original/stock/pagos si falta o cambia una autoridad. Omitir fallos documentales y verificar CI/XML originales exactos. Para cerrar T17 hay que comprobar el uso genuino de ambos scopes y su trazabilidad; W06 global todavía exige matriz T01–T20.
