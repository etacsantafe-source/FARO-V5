# FARO V5 — C1C1C2 integración física WAL al owner Maintenance — B1–B5 diferencial NO-GO

Fecha: 2026-12-01. Base B7 C1C1C1 código 1d89699f6385d3f293facd2874544420dcca04d1, CI 46724786784 XML7 PASS. **B5 NO-GO para código owner, PRE/POST, SQL16 ACTIVE, Apply, C4J1/D2B1; NO READY.**

## B1 — evidencia y brecha
C1C0 XML8, C1C1A XML5, C1C1B XML8, C1C1C0 XML6 y C1C1C1 XML7 constituyen pruebas acotadas de WAL offline, TOCTOU/ABA, journal inesperado, epoch de datos y quiescence cooperativa de diez subprocess. No repetir. FileSql16DevRootLeaseOwner.kt ya tiene SecureDirectoryStream, fileKey, control de WAL sidecars, tickets originales J1/SQL15/SQL14, journal RESTORE y replay fence. La fuente SQL15 y target SQL16 no tienen una barrera física multi-DB comprobada bajo un único punto de linealización. El gate material de un solo proceso y FileLock no excluyen un escritor ajeno que los ignore.

## B2 — comparación V4.4 y reutilización
V4.4 no presenta una snapshot SQLite WAL de cinco+cinco bases con prueba multiwriter. Mantener owner Maintenance único y las rutas certificadas sin cambiar; reutilizar los contratos GenerationStoreFiles.WORKSPACE_V2, SDS, J1+INTENT, SQL15/SQL14 ticket/fence y sus pruebas originales. No importar desde generation el writer de receipts ni abrir SQLite de source por conveniencia.

## B3 — alternativas externas
SQLite WAL: https://www.sqlite.org/wal.html y https://www.sqlite.org/walformat.html confirman sidecars y commits no necesariamente presentes en main. SQLite isolation: https://www.sqlite.org/isolation.html, ofrece snapshot por conexión, NO snapshot global en 10 DB. SQLite ATTACH: https://www.sqlite.org/lang_attach.html no da atomicidad multi-DB bajo WAL. SQLite backup API: https://www.sqlite.org/backup.html copia una DB a destino, no un epoch transaccional del conjunto. Java SDS: https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/nio/file/SecureDirectoryStream.html ancla identidad/path sin congelar writers.
A) confiar en SHA+fileKey dos veces: DESCARTAR como garantía de writers no cooperantes.
B) abrir SQLite readonly en source: DESCARTAR (riesgo de crear/modificar WAL/SHM).
C) barrera cooperativa EXHAUSTIVA de escritores de la app, detenidos bajo owner y gate, copia descriptor-only a root aislada y validación WAL-aware allí: ADAPTAR sólo después de prueba de G1/G2 real; no reutilizar ACK sintético como autoridad.
D) SQLite backup a staging externo durante quiescence real: REFERENCIA, necesita ownership de destino y coherencia inter-DB.

## B4 — contrato por gates sin cambios funcionales
G1. Inventariar puertos/owners Android que abren/escriben las cinco DB, sus procesos, WorkManager, provider, service y lifecycle, y probar una política de exclusión única. Probar que no hay escritor autorizado fuera del gate y root lease; si lo hay, STOP.
G2. Diseñar epoch de read-only snapshot sin nuevo lease exportable ni grants; owner mantiene full pointer, operation, tickets SQL14/SQL15, replay fence, INTENT y reversión. Revalidar inodos/anclaje SDS de 10 main/WAL/SHM y prohibir material -journal.
G3. Copiar sólo a staging FUERA de raíz source mediante descriptores, validar en copia las 10 SQLite con quick_check, foreign_key_check, user_version, Kitchen y WAL-only data; nunca producir SHM sobre el árbol observado.
G4. Negativas: writer no cooperante, ABA final, sidecars nuevos, cambio epoch entre source/target, shutdown/timeout/restart, host revocado, lock superpuesto, checksum/ticket ajeno. Fallar cerrado sin mutar source ni activar destino.
G5. Sólo después de G1-G4 probados, emitir nueva B5 con evidencia concreta y permiso exacto de rutas para B6/CI/XML/B7 DEV; separar del permiso C1C1C1 consumido.

## B5 — NO-GO
Las 7 pruebas multiwriter son laboratorio TemporaryDirectory. No hay inventario ni exclusión interprocesal verificada para Android real; no confundir ausencia de eventos observados con incapacidad del adversario. No código funcional ni permiso READY ahora. Próxima acción segura: auditoría READ_ONLY del G1 en ruta exacta (documentación), sin repetir B7. V2 productiva, pagos, stock real y Auto/Noche OFF; main/V4.4 intactos.
