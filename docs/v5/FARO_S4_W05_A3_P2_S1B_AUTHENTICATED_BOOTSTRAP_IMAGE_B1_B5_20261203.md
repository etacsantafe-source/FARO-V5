# P2 S1B — imagen de arranque autenticada SQL16 DEV Linux/JDK21
Unidad S4_W05_A3_P2_S1B_AUTHENTICATED_BOOTSTRAP_IMAGE_DEV. Base e364fa75fd33475030e9a015ea0a3aa934f732a6; guardia 47145754061 SUCCESS. B7 de exclusión heredada y predecesores se conserva; writer observado RELEASED 2873.

## B1 — evidencia y hueco
P1 G3B/H3/G5 autentica SQLite source/target, cinco bases por generación, WAL/SHM y un registro sólo visible en WAL; devuelve OfflineStage no arrancable. G2 comprueba operación J1/INTENT, puntero SQL15 completo, VALIDATED/no writes, predecesores SQL14/15 y fences, bajo owner real. S1B exige identidad física de puntero. El namespace nuevo deniega publicadores anteriores. Falta materializar una raíz aislada reiniciable con ambas generaciones, metadata original exacta, lock propio y un sello durable comprobable. No adoptar salida P1 antigua ni alterar origen.

## B2 — reutilización
Reusar staging material validado, root lease, presupuesto cooperativo, codecs/lectores límites, hash de contenido de G3B y namespace reservado. Referencia V4.4 sólo experiencia; no copiar infra ni migración in-place. No se repiten B7 salvo las dos regresiones G5 directamente afectadas por compartir el epoch/staging.

## B3 — alternativas
Contrastar los mismos contratos de Java Files / FileChannel y SQLite WAL (https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/nio/file/Files.html, https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/nio/channels/FileChannel.html, https://www.sqlite.org/wal.html). ADAPTAR materializar las dos carpetas privadas verificadas dentro de raíz nueva, mover sólo dentro del mismo FS y forzar registros/directorios. NO copiar árbol libre, ni abrir SQLite sobre el original, ni inferir admisión de sha autoemitido. Reabrir sólo por digest esperado conservado fuera de la imagen; el sello liga bytes y paths, no firma autenticidad ni da permiso de mutación posterior. Robustez Linux cooperativa; no promesa de corte eléctrico absoluto ni adversario con control total del FS.

## B4 — rutas y contrato
- v5/maintenance/src/main/kotlin/ar/com/faro/v5/maintenance/FileSql16DevRootLeaseOwner.kt
- v5/maintenance/src/main/kotlin/ar/com/faro/v5/maintenance/FileSql16DevExistingRecordSnapshotReader.kt
- v5/maintenance/src/main/kotlin/ar/com/faro/v5/maintenance/Sql16DevBootstrapImage.kt
- v5/maintenance/src/test/kotlin/ar/com/faro/v5/maintenance/Sql16DevOwnerOperationPhaseBindingT2Test.kt
- .github/workflows/faro-v5-p2-s1b-bootstrap-image-directed.yml
Bajo un único epoch MATERIAL se captura la proyección limitada: puntero original, J1/INTENT literal, tickets SQL14/15, journal actual y dos predecesores, dos fences originales sin fence sucesor, descriptor y marcador V2 de ambas generaciones. Repetir esa captura y comparar bytes contra la primera, además de revalidar epoch y operaciones. Stage nuevo en namespace reservado, promover las dos carpetas selladas a generaciones canónicas (sin hardlinks de los originales), escribir registros con CREATE_NEW y cotejar tamaño/hash de las 10 SQLite y eventuales sidecars. Conservar root original intacto. Finalizar con manifiesto canónico del árbol y fsync; reabrir inspección estática con el digest esperado, sin seguir symlinks y rechazando hardlinks, deriva, contenido adicional o sello ausente. Ningún host, ni Apply, ni pointer CAS de transición. Sello sin recibo externo, raíz fallada o medio escrito no se adopta.

## B5 — GO para esa unidad aislada
Cuatro pruebas nuevas: arranque canónico, J1/INTENT y WAL originales con reopen verificado y árbol fuente intacto; falta de metadata/otra operación no crea imagen; rechazo destino en el origen; sello/copia adulterados y extra no validan. Más dos G5 afectados, exacto 6 XML. Como check de apertura, sólo lectura del árbol/copia y no se prueba ejecución productiva. Tras B7, queda S1C: vínculo físico PRE/POST del host aislado con su propia concesión; S1D recuperación tras cambio CAS/journal y S1E aceptación integral Android/API35 si aplica. Stock, pagos, Apply, producción, Auto/Noche y G15 OFF.
