# W06-3E4B · Etapa Undo v17 desde restore autenticado y cinco stores canónicos
Base funcional c0ea65f49dd107afc7fb6faea00423f61b3bb042, B7 de grants 3E4A en este checkpoint. No activa ningún puntero ni inicia W07.

## B1
El testigo físico 3E3A, transacción 3E3B, CAS/recovery 3E3C, caídas 3E3D y dos grants 3E4A fueron verificados sobre fixtures cerrados. Los cuatro stores auxiliares de los fixtures de Undo no eran el conjunto canónico de FARO (eran pequeñas SQLite de soporte). T16 sí restauró un COMMIT W06 auténtico por FAROBAK2/FBS2v13 y cinco stores, sin authority/grants, usando FaroV5Household16V13StagedReplay. Falta encadenar ese restore comprobado a una etapa privada v17 apta para Undo, sin aceptar una Path o un SHA autocertificado como procedencia.

## B2
Reusar replay FBS2v13 y compare-readback de los cinco stores; conservar la lección de V4.4 de no otorgar autorización desde backups. Reusar FileDevRootLease y pin 3E3A, NOFOLLOW y migración 3E0, sin habilitar v17 en Runtime16 ni cambiar la semántica v13. La identidad lógica de origen no se altera por copiar bytes. No copiar, borrar ni montar originales del usuario; la entrada aquí es archive y restore DEV con datos sintéticos.

## B3
Descartar UPDATE de schema sobre la raíz original, adoptar una Stage pasado por el caller como autenticado, enlaces a stores originales o asignar automáticamente v17 al puntero activo. Seleccionar una copia privada, creada después de que restoreAuthenticatedV13 devuelve StagedVerified y se verifica el pin de origen bajo su préstamo exclusivo. Directorios y archivos sin symlinks/hardlinks, cinco SQLite WAL-format cerradas y originales comparados; fsync, publicar descriptor de custodia con digest esperado ligado a la prueba del restore. Fallo o crash antes del sellado no autoriza reutilizar residuos. No exportar reversas en formato v13.

## B4
Rutas exactas (dependencias store:generation → maintenance, reality y runtime en test, revalidadas):
- v5/kernel/contracts/src/main/kotlin/ar/com/faro/v5/maintenance/FileDevRootLease.kt
- v5/store/reality/src/main/kotlin/ar/com/faro/v5/store/reality/RealityW06DevUndoStageMigration.kt
- v5/store/generation/src/main/kotlin/ar/com/faro/v5/generation/FaroV5W06DevUndoStaging.kt
- v5/store/generation/src/test/kotlin/ar/com/faro/v5/generation/FaroV5Household16V13StagedReplayTest.kt
- .github/workflows/faro-v5-w06-dev-undo-authenticated-stage.yml

Generar pin sobre cinco archivos independientes bajo préstamo propio del destino. El puerto de migración sólo acepta ruta desde testigo al v17 privado, no un Path del cliente ni autoridad de Apply. Verificar antes y después schema/health, que no quedan -wal/-shm/-journal al cierre, y fsync de archivo/directorios. Publicar marker READY sin overwrite sólo tras migración y nueva verificación de origen y cinco archivos, con digest del archive y del pin. El resultado no contiene grants ni cambia selección; exige origen ID+sequence exactos de archive y registro fuente, y target distinct ID+sequence. Los puertos de operación Undo siguen acotados a grants humanos independientes. Si el origen restaurado en Workspace sigue APPLYING por pérdida tras COMMIT, no inventar una Review COMMITTED para habilitar Undo: la reconciliación histórica será obligatoria antes de hacer la nueva Review canónica.

## B5
Criterio: una prueba autentica el mismo COMMIT genuino W06 previo desde FBS2v13, comprueba los cinco stores y v17 aislado, preserva receipt/compra/gasto y prueba que el origen y el restore previo no se mutaron ni seleccionaron. Caso independiente rechaza identidad/digest falso, stage abierto o enlace y nunca habilita/borra. Verificar CI/XML originales por SHA. Sin GO de host completo ni T17/global hasta cerrar la composición operativa y las pruebas restantes. W07 BLOCKED.
