# FARO V5 — B3C3C1C1B identidad SQLite/WAL y rollback-journal (TEST ONLY) — B1–B5 diferencial
Fecha 2026-12-01, rama `work/s3-night-20261102`. Unidad `S4_W05_A3_B3C3C1C1B_IDENTITY_JOURNAL_TEST_ONLY`.
Base verificada `a93920893069aa6a2d4a722e986e31852f1415c7`, writer RELEASED epoch 2606.
**Estado: PREAUDIT DOCUMENTADO; B5 GO CONDICIONAL SOLO DOS RUTAS TEST_ONLY; NO READY ni B6 hasta guard + permiso nuevo. Owner Maintenance, SQL16 ACTIVE, C4J1/D2B1 y toda operación real siguen B5 NO-GO.**

## B1 — Evidencia exacta y hueco
- C1C0 XML8/8 PASS real, `scripts/v5/test_b3c3c1c0_wal_fixture_matrix.py` blob `43684c64efcbe77582b6396866338fffafec662f`: 10 SQLite `source15`/ `target16`, WAL poblado sin checkpoint; copia offline; jamás abrir SQLite vivo para verificación.
- C1C1A B7 PASS acotado XML5/5, CI 46696748558, guard 46696748399, código `2d362aa80f5e0e1284ea3b542b379d91f354e331`. Documento `docs/v5/FARO_S4_W05_A3_B3C3C1C1A_INTERPROCESS_WAL_B7_PASS_XML5_20261201.md` blob `8aae541316461a301582518d083c56ecf15f2957`.
- DOS BRECHAS C1C1A: byte-manifest acepta ABA de inode con idéntico contenido; no mira el `-journal` sorpresivo. Esos tests anteriores PASS **caracterizan debilidades**. No reinterpretarlos como seguridad. No repetir sus cinco casos ni editar C1C0/C1C1A certificados.
- Necesidad acotada: ensayar nuevo lector/copier `TEST_ONLY` que ata bytes a descriptor abierto + identidad `dev/ino/mode/nlink/size/ctime/mtime`, inspecciona `-journal` en inicio, intermedios y final, y comprueba digest de copias + WAL visible offline.

## B2 — V4.4 y reutilización
V4.4 no tiene un protocolo comparable de lectura SQLite WAL con escritor ajeno. Reusar la fixture original C1C0 **como dependencia de tests** sin modificarla y reutilizar sus 10 nombres/versiones/comprobación de WAL real. Generación S0A ya validó aperturas físicas del SQL16 en otro owner: **no** transfiere FileLock, leases, SQLite sessions ni autoridad a Maintenance. Se elige experimento autónomo, sin importar GenerationStoreGraph, owner Maintenance, Android ni mover contratos B7 previos.

## B3 — investigación externa / decisión
- SQLite WAL oficial https://www.sqlite.org/wal.html : WAL puede cambiar con checkpoint o proceso no cooperativo; una conexión lógicamente readonly puede crear/usar WAL-index; por eso no abrir SQLite directo en el árbol vivo.
- Formato WAL oficial https://www.sqlite.org/walformat.html y archivos temporales https://www.sqlite.org/tempfiles.html : `-shm` no es un recibo, WAL y DB deben leerse como conjunto coherente; negar `-journal` mezclado.
- SQLite URI https://www.sqlite.org/uri.html : `immutable=1` no sirve para extraer datos committed exclusivamente en WAL; validar `mode=ro` SOLO en copia fuera del árbol origen.
- Linux openat2(2) https://man7.org/linux/man-pages/man2/openat2.2.html y Java SecureDirectoryStream https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/nio/file/SecureDirectoryStream.html : descriptor/fstat, O_NOFOLLOW + dirfd pueden mejorar confinamiento, pero ni chequeos de pathname ni fstat convierten copias interprocesales en un snapshot transaccional; el prototipo Python no certifica Android/JVM.
Alternativa A hash/size dos veces: DESCARTAR (ABA/journal demostrado). B `sqlite3.connect` readonly en fuente: DESCARTAR (sidecars y escritor externo). C descriptor `os.open(O_RDONLY|O_NOFOLLOW|O_CLOEXEC)` + `fstat` + `lstat`, revisión journal y triple-manifest sobre origen/destino aislado: ELEGIR SOLO TEST. D SQLite Online Backup/lock de todos los writers: REFERENCIA FUTURA, no permitido para owner inerte. Hipótesis falsable: detectar los dos huecos previos en experimentos deterministas, sin asegurar carreras arbitrarias.

## B4 — scope exact2 y aceptación
Dos rutas NUEVAS, exclusivamente test+CI:
1. `scripts/v5/test_b3c3c1c1b_identity_journal_guard.py`
2. `.github/workflows/faro-v5-s4-w05-a3-b3c3c1c1b-identity-journal-test.yml`
Probar 8 casos originales: (1) diez SQLite con WAL sin checkpoint, filas visibles offline y origen inalterado; (2–4) ABA inode idénticos bytes en main / WAL / SHM, todos RECHAZADOS; (5) journal preexistente RECHAZADO; (6) journal creado por subprocess externo entre manifiestos RECHAZADO; (7) journal creado a mitad de copia RECHAZADO; (8) swap de inode del main entre `fstat` y lectura RECHAZADO. XML original tests=8 errors/failures/skipped=0 y nombres únicos. Workflow Linux Python3 stdlib, preflight READY exact2 en HEAD padre, artifact XML. No redirigir salida a fuente ni usar mutable JDBC/Android. Si falla siquiera un caso, B7 RED_FIX/NO-GO. Usar `FARO-UNIT:S4_W05_A3_B3C3C1C1B_IDENTITY_JOURNAL_TEST_ONLY` en commit funcional.

## B5 — auditoría adversarial, alcance autorizado y NO-GO
**GO CONDICIONAL exclusivamente al laboratorio TEST_ONLY de 2 rutas** después de guard documental SUCCESS y permiso nuevo READY. Rechazar symlink/hardlink y files no regulares; mantener sin sidecars nuevos en fuente en estos experimentos; verificar que la mutación adversaria afecta la fuente exclusivamente dentro de TempDir. La presencia de journals puede ser fugaz y un adversario no cooperativo puede hacer ABA+mtime forged/rename después del último chequeo: ni hash ni metadata múltiple garantizan atomicidad. Tal caso es NO-GO para activar owner, PRE/POST, source-target snapshot simultáneo o SQL16 ACTIVE. Sin pagos, stock real, Review/Apply, V2 productiva, Auto/Noche, intervención G15, main/V4.4, permisos globales.
Después de B7 experimental, siguiente `B3C3C1C1C`: analizar owner-bound snapshot de cinco+cinco DB con escritor no cooperativo; exigir protocolo de quiescence real antes de READY productivo. No confundir 8 PASS con seguridad interprocesal general.
