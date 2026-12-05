# FARO V5 — B3C3C1C1A interprocess WAL test-only delta B1–B5
2026-12-01. Unidad S4_W05_A3_B3C3C1C1A_INTERPROCESS_WAL_TEST_ONLY.
Base SHA 6ba274894aa4fbe155bd48a0ccd9c2f79cb20240. Estado DOCUMENTADO, guard pendiente; **NO READY/B6/B7 aún**.
Preauditoría precedente: docs/v5/FARO_S4_W05_A3_B3C3C1C1A_INTERPROCESS_WAL_RACE_B1_B5_20261201.md (blob 58efba728f06eec0caba9e89bb05998fe1b50fec). Este delta reduce el scope experimental a cinco preguntas verificables y **no** extiende el B5 del owner.

## B1 — evidencia diferencial
C1C0 B7 PASS original XML8/8, code d733b4f0, run 46695118142, guard 46695117918, checkpoint 6ba27489 con guard 46695620971 SUCCESS. No repetir sus ocho tests. Cinco ensayos locales de C1C1A sobre una dependencia TEST_ONLY de C1C0: 5/5 PASS aún **sin CI**; a) proceso externo con INSERT en WAL y b) cambio de user_version externo provocan rechazo del snapshot (puede fallar cerrado por WAL desaparecido al cerrar conexión externa); c) reemplazo de WAL por symlink es rechazado; d) reemplazo inode/main por contenido igual NO es detectado por manifest basado sólo en hash+size; e) un rollback -journal inesperado también evade ese manifest. Las dos últimas son vulnerabilidades documentadas, no pruebas de seguridad del owner.

## B2 — comparación/reutilización
V4.4 no aporta host SQLite WAL interprocesal. Reusar exclusivamente scripts/v5/test_b3c3c1c0_wal_fixture_matrix.py existente y sus fixtures temporales, con import Python TEST_ONLY, sin modificar ese script B7 PASS. No importar librería app/generation ni llamarlo desde Android, C4J1, FileSql16DevRootLeaseOwner.

## B3 — opciones y fuentes verificadas
SQLite https://www.sqlite.org/wal.html y https://www.sqlite.org/walformat.html: writer externo puede hacer checkpoint, quitar/mutar sidecars; un readonly no es garantía de no modificación de WAL-index. SQLite https://www.sqlite.org/uri.html: mode=ro vs immutable difieren. A) dormir y esperar una carrera eventual: DESCARTAR por indeterminismo; B) escribir en mismo proceso: DESCARTAR por no caracterizar host externo; C) usar subprocess Python real con secuencia determinística de callback entre manifest y copia, aceptar exclusivamente falla cerrada o demostrar explícitamente blind spots: ELEGIR TEST_ONLY; D) tratar dos hashes como CAS/owner: DESCARTAR. Datos obtenidos en TEMP no demuestran adversario arbitrario.

## B4 — scope exact2 y aceptación
NUEVAS dos rutas EXCLUSIVAS, luego de guard y READY:
1. scripts/v5/test_b3c3c1c1a_interprocess_wal_race.py
2. .github/workflows/faro-v5-s4-w05-a3-b3c3c1c1a-interprocess-wal-test.yml
Exactamente CINCO tests stdlib: proceso externo INSERT WAL (fail closed por digest o sidecar faltante), versión mutada por externo (fail closed), swap de WAL con symlink (fail closed), reemplazo ABA mismo contenido con cambio inode (demostración de aceptación peligrosa de manifest de bytes), -journal inesperado (demostración del hueco). Los últimos dos tests PASS significan **brecha confirmada**, nunca admission. Workflow Linux con preflight exact2, XML original 5 cases/0 red y artifact, sin ejecutarse sobre raíz de app. Permiso previo BLOCKED no reutilizable.

## B5 — auditoría adversarial
GO condicional SOLO para publicar/prueba TEST_ONLY de esas cinco conductas; requiere guard documental SUCCESS y permiso independiente exact2. Prohibido arreglar manifest C1C0 en la misma unidad (cerrado); detectar hueco y mantener C1C1 OWNER/SQL16 ACTIVE B5 NO-GO. No prometer consistencia ante procesos no cooperativos, ABA ni -journal. No hay autorización C4J1/D2B1, Apply, V2 productiva, pagos, stock, Auto/Noche, Android. Writer CAS adquirido y liberado antes de CI.
