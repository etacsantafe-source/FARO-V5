# FARO V5 — C1C1C1 diez subprocess SQLite/WAL — B7 PASS XML7 original

2026-12-01. Rama work/s3-night-20261102. Unidad S4_W05_A3_B3C3C1C1C1_MULTIWRITER_QUIESCENCE_TEST_ONLY.
**B7 PASS sólo TEST_ONLY; NO owner Maintenance, SQL16 ACTIVE, PRE/POST, Apply ni producción.**

## B7 — evidencia verificable
- B1–B5: docs/v5/FARO_S4_W05_A3_B3C3C1C1C1_MULTIWRITER_QUIESCENCE_TEST_DELTA_B1_B5_20261201.md, blob 3509a18a8c64be9eb70e2eeda7aa2979ebcf2897, guard 46723692404 SUCCESS. READY exact2 HEAD padre ff81df171d5b569ae2c8f97074428452601cc49a, guard READY 46723954713 SUCCESS.
- B6 code SHA 1d89699f6385d3f293facd2874544420dcca04d1, FARO-UNIT exacto, diff sólo dos rutas NUEVAS TEST_ONLY: scripts/v5/test_b3c3c1c1c1_multiwriter_quiescence_guard.py blob 8c4f901b12296f45d7c0b5f4ec5a62bd04be49c7; .github/workflows/faro-v5-s4-w05-a3-b3c3c1c1c1-multiwriter-quiescence-test.yml blob 90e8408717736f44fb63be8704a77eb1ac86de8d.
- Guardia código 46724786492 completed SUCCESS. CI 46724786784 completed SUCCESS sobre SHA exacto; job 142919635227 SUCCESS con preflight exact2 y verificador XML7. Artifact ORIGINAL 15528586716 faro-b3c3c1c1c1-ten-subprocess-original-xml7, no expirado.
- Comprobación INDEPENDIENTE descargando ZIP: SHA256 33e224fb01f9737b11800310a2aed750a6e372ebe79d6fd95293a8a5989557fb coincide con GitHub Actions. Único contenido TEST-MultiwriterQuiescenceGuardTest.xml SHA256 81a7e69f8a9efa6da70e091dcda2f5618dfdf87dc3924307638dea7633915119. XML original: tests=7, failures=0, errors=0, skipped=0 y 7 nombres únicos.
- Siete casos certificados: diez procesos registrados y ACK; ACK faltante; nonce+PID falsificados; reinicio con identidad distinta; writer externo no registrado; revocación en ventana de copia; timeout con release de hijos cooperantes y cierre de subprocess. Se usan 10 DB SQLite WAL reales en TemporaryDirectory y lecturas SQLite exclusivamente en copia offline.

## Alcance y reserva
ACK y epoch de laboratorio no garantizan ausencia global de escritores hostiles ni atomicidad de 10 bases; otro proceso puede ignorar barrera, FileLock, ownership por UID o hacer race tras el último chequeo. No extrapolar a owner Maintenance, PRE/POST, SQL16 ACTIVE, C4J1/D2B1, V2 productiva, pagos, stock real, Auto/Noche. No se repitieron suites B7 históricas. Se consume READY a BLOCKED y se marca B7 VERIFIED únicamente TEST_ONLY; next C1C1C2 inventario de writers y frontera owner con B5 NO-GO, writer liberado tras checkpoint.
