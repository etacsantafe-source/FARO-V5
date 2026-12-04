# W06-3D · Completar T16 sobre COMMIT real y FAROBAK2/FBS2v13
Base 20d90c768a0aebf46b499b7d34a08ad41f98ecd7. W06-3C B7 1/1 con XML original y pruebas físicas; W06-2A conserva su alcance histórico con fixture sintético. TEST_ONLY Linux DEV, no ruta nueva de runtime.

## B1
Entre la copia física certificada y la restauración semántica 2A queda un hueco: preservar el enlace v2, recibo y dos efectos reales después de transportar a una generación separada sin transportar grants/capacidades. El soporte Evidence/Auxiliary del fixture W06-3C son sondas SQLite (versión e integridad); no deben tratarse como esquema semántico. Manifiesto FBS2v13.matchesSource liga ID y sequence exactos y el manifiesto semántico tiene digest: no editar un campo fuente aislado.

## B2
Conservar conducta de V4.4 de backup sin autoridad efectiva, no su código. Reusar pin POST W06, subprocess after-COMMIT, copiador del B7 3C, lectores sealed y restore SQL16 2A. Reusar constructores canónicos CommercialEvidence typed/semantic V2, WebEvidence y AuxiliaryReceipt V4 en fixture, más Workspace y Reality ya reales. No confundir reabrir copia física con activar o reinstalar un destino. No repetir la fixture v1.

## B3
USAR copia del WAL bajo barrera de los cinco antes de checkpointar sólo la copia, ver https://sqlite.org/wal.html y la recuperación del WAL documentada en https://www.sqlite.org/walformat.html. Lectura semántica sólo cuando copia esté cerrada/sin sidecars. DESCARTAR exportar originales con immutable, o cinco Online Backup separados sin una raíz común (https://sqlite.org/backup.html). USAR autenticación FAROBAK2 ya certificada y v13 con source pointer exacto (https://www.rfc-editor.org/rfc/rfc5116); digest único no sustituye autenticación. DESCARTAR nuevo contenedor, copiar grant a destino, o dar a generation un host Apply público para obtener la muestra. El grafo de módulos permite test generation + salida efímera de maintenance, no dependencia circular.

## B4
Rutas exactas TEST_ONLY:
- v5/maintenance/src/test/kotlin/ar/com/faro/v5/maintenance/Sql16DevOwnerOperationPhaseBindingT2Test.kt
- v5/maintenance/build.gradle.kts
- v5/store/generation/src/test/kotlin/ar/com/faro/v5/generation/FaroV5Household16V13StagedReplayTest.kt
- .github/workflows/faro-v5-w06-sql16-authenticated-wal-restore.yml
Desde JavaExec test en maintenance generar raíz sintética con tres support stores canónicos antes de pinning. Mismo Apply W06, halt 79, copia bajo root lease. Reutilizar captura 3C, conservar ambos árboles originales. Emitir sólo copia privada de cinco DB cerradas e identidad fuente completa; consumir el mismo directorio efímero en generation test, no subirlo como artefacto. Crear espejo STAGED en una raíz aparte (ID stage = ID fuente exportado para que capture genere el manifest correcto, active sentinel distinto en ese espejo). Mantener otro root para restore, con pointer de origen auténtico reproducido por fixture y destino distinto. Capturar FBS2 base vía lector SQL16 existente y las partes reserv/consumo/Kitchen mediante lectores typed; si el fixture no generó stock, assert vacíos en lectura y no inventar datos. Sellar v13 existente; reusar restore autenticado sin ampliar autoridad ni tocar el puntero.

## B5
GO acotado a caso real dirigido: fixture actual v2, identidad origen (ID+sequence) exacta; ciphertext modificado o secuencia equivocada no cambian stage inicial; restore tras caída conserva una Review canónica/tx/fingerprint, ambos efectos, sello exacto y un receipt COMMITTED; policy y grants ausentes, contadores nuevos, hashes de los originales y puntero inalterados; no App, Undo ni Apply sobre destino. Verificar cinco owners canónicos al capturar y releer el stage, XML original. Si no es posible mover bytes desde maintenance sin perder origen, no rebajar T16: RED_FIX en esta unidad o volver a B4. W06-4 y T17 siguen pendientes.
