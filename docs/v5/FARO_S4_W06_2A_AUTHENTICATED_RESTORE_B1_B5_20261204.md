# W06-2A: preauditoría diferencial del restore SQL16 autenticado
Base 7d7eaa7450ce4356ade1a973ab71542182be4dbb, guardia 47315822764 SUCCESS. W06-0B 3/3, W06-0C 5/5 y W06-1 5/5 permanecen certificados. Permiso previa revisión BLOCKED. Unidad S4_W06_2A_SQL16_RESTORE_PROVENANCE_TEST_ONLY.

## B1
FBS2v13 conserva los bytes autentificados desde las capas de Household y los datos semánticos de Reality. SemanticBackupSetCodec conserva provenanceLabel y el recibo; el replay apila restore semántico, Finance9 y migraciones Household hasta SQL16. Falta una prueba conjunta del destino SQLite con compra, gasto marcado y único recibo W06, que demuestre también la ausencia de autoridad previa. Continúa desde FARO_S4_W06_2_RECEIPT_RESTORE_AUTHORITY_BOUNDARY_20261204.md.

## B2
Se mantiene el contrato S4 P07 opción A y el antecedente V4.4 del recibo durable (comparación integral ya auditada, sin código V4 reutilizable). Reutilizar FaroV5Household16V13StagedReplayTest, FaroV5FiveStorePortableBackupCrypto y el flujo real de replay; no repetir las pruebas existentes ni modificar sus resultados.

## B3
Alternativas conservadas: (A) marca de procedencia existente autenticada junto a filas y receipt, (B) extensión tipada retenida en Reality si no sobreviven los datos, (C) restaurar grants o sidecar mutable, rechazados. Validar físicamente A primero: un encode/decode aislado no basta.

## B4
GO TEST_ONLY, exactamente dos rutas: v5/store/generation/src/test/kotlin/ar/com/faro/v5/generation/FaroV5Household16V13StagedReplayTest.kt y .github/workflows/faro-v5-w06-sql16-restore.yml. Agregar un único caso dirigido con compra sintética en la sección Household, gasto marcado, recibo fixture y grant/policy ya usados antes de exportar. Verificar autenticación antes del replay, las filas y receipt exactos por lectura SQL16 nueva y ausencia de ACL/grant y privilegios. Comprobar fuente/puntero intactos, replay idéntico y rechazo de ciphertext alterado. La prueba no es Apply ni certifica atomicidad funcional o Undo.

## B5
Adversarial: ciphertext alterado no instala datos; grant histórico no puede recuperarse como derecho; el mismo archive es idempotente y no duplica los efectos; origen no mutado y puente no activa el destino. Ninguna fuente productiva, pagos, stock del usuario, Auto/Noche o W07. GO únicamente tras guardia y permiso exact2 separado. Si el marcador se pierde o cambia, B7 no PASS y no montar W06-2 sin resolverlo.
