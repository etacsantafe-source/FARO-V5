# FARO V5 — B3C3C1C · source SQL15 / target SQL16 SQLite físico con WAL — preparación diferencial B1–B5

Fecha: 2026-12-01. Rama work/s3-night-20261102; base 19a5a50fc89ac4fe2e638452a9e47ca2ff4ea1f1.
Estado: **B1–B4 preparatorios; B5 NO-GO; NO READY/B6/B7**. Dependencia inmediata B3C3C1B original SQL14 ticket/fence aún no certificada.

## B1 — Evidencia
B3C3A observó estructura de 5 DB/sidecars y B3C3B SHA del target SQL16; B3C3C0 certificó SHA source SQL15 usando fixture de bytes sintéticos; B3C3C1A (CI 46678591593 XML72) enlazó ticket/fence SQL15 previo. Ninguno de estos hechos prueba SQLites físicamente válidos con journal WAL contemporáneo ni atestiguación de ambos extremos en una única observación Maintenance. S0A apertura física SQLite SQL16 3/3 B7 PASS histórico, **NO repetir** y NO trasladar su autorización a owner actual. El componente generation FileSql16WalPhysicalVerificationReceiptDev.kt es escritor de receipt bajo OTRO owner y puede crear archivos: NO llamarlo desde Maintenance reader.

## B2 — V4.4 y reutilización
V4.4 no aporta snapshot WAL verificable. Reutilizar sólo contrato de cinco archivos GenerationStoreFiles.WORKSPACE_V2, FileSql16DevRootLeaseOwner, B3C3C0/B3C3B verificados y preflight físico de generación como REFERENCIA de validación, sin inversión de dependencia ni cesión del FileLock. Mantener SQL16 ACTIVE OFF.

## B3 — Opciones contrastadas con fuentes primarias
- SQLite WAL https://www.sqlite.org/wal.html: leer SQLite WAL requiere analizar -wal/-shm; incluso un open de DB 'read-only' puede crear sidecars si faltan (REFERENCIA y prueba negativa).
- SQLite formato WAL https://www.sqlite.org/walformat.html: bytes de main y sidecars no constituyen por sí mismos un snapshot coherente; no destruir ni recrear WAL; check externo no equivalente a snapshot atómico.
- SQLite Online Backup API https://www.sqlite.org/backup.html: crea snapshot, pero requiere conexión/destino y podría escribir; DESCARTAR en observador Maintenance estrictamente inerte; posible REFERENCIA para preparación TEST aislada.
- Oracle JDK21 SecureDirectoryStream https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/nio/file/SecureDirectoryStream.html: ADAPTAR para inspeccionar identidad sin seguir enlaces, pero no aporta semántica SQLite.
Alternativa A: simplemente hash de cinco .db sin -wal: RECHAZAR (datos confirmados pueden residir en WAL).
B: open SQLite readonly directamente en árbol owner con sidecars opcionales: RECHAZAR hasta demostrar cero mutación, no reentrancia indebida y aislamiento contra otro escritor.
C: preparar fuente+target reales y sidecars en fixture aislado ANTES de adquirir owner, exigir identidad SDS bajo owner y verificar con lector físico que sea estricto/no mutante; EVALUAR. Probar pre/post hashes de árbol y WAL/shm, secuencias y errores; no asumir que quick_check por sí solo prueba equivalencia semántica.
D: snapshot SQLite backup/VACUUM a destino fuera de raíz observada: potencialmente apto para ensayo aislado, NO aceptable como lector inerte de producción.

## B4 — Contrato de investigación y criterios
Precondiciones: cerrar B3C3C1B por B7 y obtener evidencia de su SHA; demostrar con fixture real de SQLite cinco DB fuente SQL15 y cinco destino SQL16, con WAL populated/cerrado/abierto controlados; dueños de filesystem y DB no simultáneos si hay riesgo de deadlock; conservar FileLock propietario en Maintenance; no mkdir, open con CREATE, migración, receipt, cambios de schema ni SQL16 ACTIVE en observador.
Negativos mínimos futuros: WAL con commits no checkpointed; SHM ausente; sidecar alias/symlink; -journal material; origen distinto; target extraño; schema version incompatible; foreign_keys/quick_check fallidos; cierre/revocación host; escritura fuera del owner; modificaciones detectadas a pesar de modo readonly; dos extremos incoherentes y race no cooperativa. Registrar cómo se comprueban de forma no invasiva integridad SQLite, semántica WAL y snapshots consistentes; no confundir lectura de 5 DB con AtomicApply. Diseño de rutas exactas diferido para no otorgar permiso prematuro.

## B5 — Decisión adversarial
**NO-GO** para READY, B6/B7 o declarar SQL16 ACTIVE: falta B3C3C1B histórico y prueba de que un verificador físico no escriba ni sidecars bajo owner. No proporcionar canal/raw lease ni reutilizar constructor generation. Tras B7 SQL14 se reauditarán dependencias concretas, exact paths y alternativas; no repetir pruebas de S0A ni unidades B7 certificadas. D2B1/C4J1, PRE/POST, pagos, V2 productiva, Auto/Noche OFF.
