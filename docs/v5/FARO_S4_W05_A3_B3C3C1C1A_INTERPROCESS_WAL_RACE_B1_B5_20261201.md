# FARO V5 — B3C3C1C1A Interprocess WAL adversarial sandbox, TEST ONLY — B1–B5
Fecha 2026-12-01; base SHA d733b4f0bf8bc9088153f53c51d73d03af4992eb.
Unidad propuesta S4_W05_A3_B3C3C1C1A_INTERPROCESS_WAL_TEST_ONLY.
**B5 GO condicional SOLO para experimentos TEST ONLY aislados tras guard; NO READY/B6 antes. C1C1 OWNER B5 NO-GO.**

## B1 — evidencia y brecha
B3C3C1C0 B6/CI 46695118142, original XML8/8 y código d733b4f0 PASS verificados. Copia de diez DB SQLite WAL capturadas sin concurrentes, pruebas negativa de carrera inyectada con el MISMO proceso. Falta probar con un PROCESO EXTERNO que mantenga un WAL abierto y altere bytes entre manifest/copias. Una carrera determinística no da atomicidad. No reabrir S0A, B3C3C1B, C1C0.
- GenerationStoreFiles.WORKSPACE_V2 fuente v5/maintenance/src/main/kotlin/ar/com/faro/v5/maintenance/GenerationAuthorityStoreGraph.kt: REALITY reality.db, COMMERCIAL commercial-evidence.db, WEB web-evidence.db, AUXILIARY auxiliary.db, WORKSPACE workspace.db; prototipo C1C0 coincide. Aun así los tests no portan los metadatos de generaciones originales.
## B2 — comparación y reutilización
V4.4 no aporta WAL físico con manifiesto cross-process. Reutilizar helper C1C0 solo a través de imports TEST ONLY sin modificarlo; Python sqlite3 estándar y subprocess, TemporaryDirectory. No tocar :maintenance, :generation, C4J1 ni archivos certificados. No crear/consumir receipt, FileLock productivo ni selector SQL16.
## B3 — alternativas, investigación
Documentación primaria: https://www.sqlite.org/wal.html (WAL/shared-memory), https://www.sqlite.org/isolation.html (concurrent snapshots), https://www.sqlite.org/uri.html (mode=ro/immutable); https://www.sqlite.org/walformat.html (WAL-index).
A) comparar main DB SHA una vez: DESCARTAR.
B) abrir directamente origen mode=ro: DESCARTAR por sidecars.
C) subprocess autónomo autor del WAL, prueba de race controlada con signals/fences temporales, snapshot externo, manifests dobles que fallan cerrado: ADAPTAR TEST ONLY.
D) confundir test de carrera con seguridad frente a escritor no cooperativo arbitrario: DESCARTAR; existe ventana ABA incluso con dos hashes.
## B4 — scope futuro exact2 + pruebas
Rutas previstas:
1. scripts/v5/test_b3c3c1c1a_interprocess_wal_race.py
2. .github/workflows/faro-v5-s4-w05-a3-b3c3c1c1a-interprocess-wal-test.yml
Matriz mínima: proceso externo WAL commits; test sin carrera con copia fuera de raíz; mutación externa tras primer manifest detectada; -shm/-wal faltante; cambio user_version; digest modificado; revocación simulada; error de subprocess y limpieza sin borrado de source. CI scoped Linux Python stdlib y XML original 0 red, sin exigir que reproduzca race no determinista a tiempo real (usar barreras/eventos). El test NO prueba host no cooperativo ni integridad de un snapshot general.
## B5 — adversarial
GO condicional SOLO TEST ONLY cuando documento + guard y permiso exact2 estén verificados; mantener owner/read-only/SQL16 ACTIVE NO-GO. Ningún hallazgo de test puede activar C4J1, PRE/POST, CAS ni V2 productiva. Sin permisos para productivo ni propagación del writer a otros repositorios. Autorización humana de pagos/Auto/Noche inexistente.
