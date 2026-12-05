# FARO V5 — W05-A3 B3C3C1A: matriz de prueba SQLite WAL sin efectos
Fecha 2026-12-01. Baseline 98a272e257487f27f2d7be827d1897436613a4ad. B1–B5 de alcance sintético de prueba. NO-GO para B6/READY.
## B1
El lector preexistente ActiveSqlitePreflight usa SQLite READONLY|NOFOLLOW sobre DBs existentes, verifica user_version, tablas, quick_check y FK. Sin embargo, SQLite puede crear sidecars -wal/-shm para lectura WAL; el constructor FileStorageGenerationLayout crea generations/ incondicionalmente. Graph físico original no garantiza NO-mkdir.
## B2
Reutilizar esquemas y 5 nombres WORKSPACE_V2; evidencia S0B1A/B/C1/C2 y B3C3A/B/C0; V4.4 no aporta prueba SQLite. No repetir XML 65 previos.
## B3
DESCARTAR immutable=1 para lectura de WAL comprometido, y lectura sin snapshot FS o con mkdir implícito. CANDIDATO: preflight sobre árbol existente y descriptor anclado; fail-closed si se requieren nuevos sidecars; opens read-only con sidecars seguros ya existentes y relectura de identidad.
## B4
Matriz: cinco DB source SQL15 y cinco target SQL16, formato y user_version exactos; committed WAL contra main DB antiguo; -wal/-shm ausente/ilegítimo/symlink/alias; nlink=1; source WAL alterado; temp root swap; FileLock competidor; revoke host; invalid pointer/operation; XML real por caso; snapshot de bytes/tamaños/fileKey/sidecars antes y después; jamás CREATE ni mutación journal/fence/receipt. Inspeccionar callgraph FileStorageGenerationLayout, ActiveSqlitePreflight, RealityStore y KitchenRowsPort antes de seleccionar rutas.
## B5
NO-GO B6 hasta que un diseño acotado elimine todos los constructores que crean rutas y demuestre lectura física reproducible con WAL sin sidecar changes. NO emitir permiso ni actualizar fase ACTIVE. Esto es preparación, no nueva suite PASS.