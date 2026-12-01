# FARO V5 — B3C3C1C1C1 interprocess writer quiescence handshake (TEST ONLY) — B1–B5 diferencial

2026-12-01. Rama `work/s3-night-20261102`. Base `075512370e35782044cb108464f94bb9382f2bfc`. Unidad propuesta `S4_W05_A3_B3C3C1C1C1_MULTIWRITER_QUIESCENCE_TEST_ONLY`.
**Estado PREAUDIT DOCUMENTADO; B5 GO CONDICIONAL SOLO PARA DOS ARCHIVOS TEST_ONLY NUEVOS, NO READY ni B6/B7 hasta guard documental SUCCESS y permiso individual nuevo. B5 NO-GO para Maintenance real, SQL16 ACTIVE, PRE/POST y Apply.**

## B1 — evidencia exacta y hueco
- B3C3C1C1B B7 PASS TEST_ONLY, código `e1aa51a89ec959ca125ec327548e9807ac54ad70`, CI `46719636452` XML8/8 y guard `46719636239`. Verificación de identidad dev/inode/path, SHA y rollback-journal en lector experimental offline: NO equivale a snapshot atómico de diez DB.
- B3C3C1C1C0 B7 PASS exclusivamente TEST_ONLY, código final `501e0c4247434b2e4a7ce6472cd45304118c58b1`, CI `46722926750` XML6/6 y guard `46722926745`; B7 durable en `docs/v5/FARO_S4_W05_A3_B3C3C1C1C0_CROSS_DB_EPOCH_B7_PASS_XML6_20261201.md`, blob `a689e43b597634e43e1b6a1d78747ce2fa034283`, checkpoint `075512370e35782044cb108464f94bb9382f2bfc`, cierre documental guard `46723295980` SUCCESS. No repetir XML8 ni XML6.
- Falta un pacto interprocesal verificable entre los diez writers. El marcador de epoch sintetizado por C1C1C0 detecta diferencias persistentes pero NO impide un writer paralelo, cambios transitorios ni garantiza linealización. El `SingleProcessMaterialWriteGate` del Maintenance owner es local al proceso; `FileLock` es advisory, escritor ajeno puede ignorarlo. C4J1/D2B1 siguen NO-GO.

## B2 — comparación V4.4 y reutilización
V4.4 no aporta barrera de diez escritores SQLite WAL. Reutilizar SIN CAMBIOS `scripts/v5/test_b3c3c1c0_wal_fixture_matrix.py`, `scripts/v5/test_b3c3c1c1b_identity_journal_guard.py` y `scripts/v5/test_b3c3c1c1c0_cross_db_epoch_guard.py` solamente como fixtures/dependencias de tests aislados. No copiar código a Maintenance ni importar writer GenerationStoreGraph. Diseñar una única abstracción experimental por proceso con sesión efímera, run/nonce, lista fija de DB y estado ACK/RELEASE/revoked, no un permiso exportable real.

## B3 — alternativas con fuentes primarias
SQLite WAL https://www.sqlite.org/wal.html y aislamiento https://www.sqlite.org/isolation.html: cada lector obtiene un snapshot de conexión, no una fotografía conjunta de diez bases independientes. SQLite ATTACH https://www.sqlite.org/lang_attach.html: bajo WAL no asegura atomicidad grupal entre DB. `fcntl`/FileLock advisory solo protege cooperantes; no fortalece frente al que ignora bloqueo. Comparación:
A) reutilizar `FileLock` actual como autoridad global: DESCARTAR.
B) aceptar diez hashes y epoch escrito por caller como bloqueo: DESCARTAR.
C) protocolo experimental de quiescence con 10 subprocess writers registrados (handshake por nonce y ACKs antes de copia, con REVOKE/RELEASE), validando que sus conexiones dejan de escribir: ELEGIR **SOLO COMO CARACTERIZACIÓN TEST**.
D) Linux filesystem snapshots/btrfs/LVM o backup SQLite en raíz ajena: REFERENCIA futura dependiente de infraestructura, no otorgar owner en Android.
E) pausa cooperativa sin prueba de que NO EXISTE proceso escritor ajeno: DESCARTAR como prueba de ausencia global de carreras. Hipótesis falsable: un ACK parcial, identidad ABA, release prematuro o writer no registrado deben causar FAIL CLOSED en el prototipo; ACK total sintético no demuestra quiescence en runtime.

## B4 — alcance exacto y test plan
Dos rutas NUEVAS autorizables tras guard+READY:
1. `scripts/v5/test_b3c3c1c1c1_multiwriter_quiescence_guard.py`
2. `.github/workflows/faro-v5-s4-w05-a3-b3c3c1c1c1-multiwriter-quiescence-test.yml`.
Siete casos originales diferenciales (NO volver a correr las suites anteriores):
1. Diez subprocess con DB SQLite/WAL reales y sesión de prueba correctamente registrados; todos ACK+permanecen quiescentes, copia offline con 10 bases y epoch coherente; sin escritura en root observado por el lector.
2. Falta ACK de un writer: STOP antes de snapshot.
3. ACK identidad/nonce forjado por proceso distinto: STOP.
4. Writer termina y reinicia con identidad diferente mientras mantiene mismo nombre DB: STOP aun si bytes coinciden.
5. Writer deliberadamente no coopera e inserta WAL tras ACK de otros: cambio detectado, NO-GO.
6. Barrera REVOKED mientras copia: abortar y no declarar snapshot válido.
7. Fracaso/timeout libera SOLO procesos cooperantes propios y no deja daemon ni escritor de prueba retenido; no afirmar liberar uno ajeno.
Los subprocess deberán estar acotados en tiempo y terminarse en cleanup incluso ante test failure; `TemporaryDirectory` exclusivo, nada de sqlite3 sobre fuente real, sidecars creados exclusivamente por sus writers de prueba. XML propio tests=7, failures=errors=skipped=0, nombres únicos; CI Linux Python stdlib, exact2 preflight obligatorio desde HEAD^, artifact XML original. Si una prueba demuestra que el diseño permite falsa aceptación, B7 RED_FIX/NO-GO; no degradar el assert.

## B5 — adversarial y disposición
**GO CONDICIONAL únicamente para el laboratorio de DOS rutas después de guard documental exitoso y permiso READY exact2 de la misma unidad.** No se autoriza un mecanismo de producción ni se llama `FileSql16DevRootLeaseOwner` desde el test. Prohibir usar ACK sintético como certificación de exclusión de escritores externos o snapshot atómico. Enumerar shadow writers, journal material, WALS sin checkpoints, ABA, PID reuse, process crash, deadlock y archivos/sidecars fuera de temp. Si el propio experimento demuestra que no hay manera de detectar a un escritor externo que engaña o evade la barrera, dejar NO-GO para owner y documentarlo aunque siete casos pasen.
No READY global; no código de Maintenance, C4J1, D2B1, PRE/POST, SQL16 ACTIVE, Apply/AtomicApply, V2 productiva, pagos, stock real, Auto/Noche, instalación G15, main/V4.4 ni secretos. Paso siguiente tras guard: READY exact2 TEST_ONLY independiente, después B6/CI7/B7 por SHA. Si B5 no se sostiene, permanecer DOCUMENT_ONLY.
