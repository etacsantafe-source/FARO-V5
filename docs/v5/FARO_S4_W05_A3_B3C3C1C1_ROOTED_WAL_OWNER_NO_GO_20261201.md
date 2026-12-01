# FARO V5 — B3C3C1C1 owner-bound SQLite WAL reader: dependency audit NO-GO
Fecha 2026-12-01. READ_ONLY, no B6/READY.

## B1 — dependencia diferencial
B3C3C1B ticket/fence SQL14 B7 PASS original XML84. B3C3C1C0 prueba aislada planeada, aún no certificada al redactar. No hay método Maintenance que abra diez DB SQLite físicos mientras preserve identity bajo mismo SDS/owner. El código de :store:generation contiene SQLite test-only, pero :maintenance NO depende de SQLite ni de generation. Copiar diez archivos bajo un owner coopera localmente pero NO es snapshot atómico contra otro proceso que ignore FileLock.

## B2 — reutilización y límites
No reabrir B3C3A/B/C0/C1A/B, S0A ni V4.4. Reusar holder Maintenance existente, reader SDS NOFOLLOW, snapshots SHA y B3C3C0/B3C3B. El nuevo test C1C0 no autoriza un runtime SQLite reader.

## B3 — alternativas
A) llamar a constructor generation/SQLite en :maintenance: NO por dependencia inversa y posible creación de WAL/SHM.
B) operar directamente DB live mode=ro: NO por posible escritura -shm y carrera.
C) hacer snapshot offline con copia sobre directorio aparte y verificar hash antes/después, pero sin quiescence hostil: NO da atomicidad, necesita modelo de capturas bajo propietario real y fail closed.
D) disponer socket externo/host que exporte snapshot: NO por violar boundary y permisos.
Fuentes https://www.sqlite.org/wal.html , https://www.sqlite.org/uri.html , https://www.sqlite.org/walformat.html.

## B4 — contrato de investigación futuro
Tras B7 C1C0, revisar resultados reales y diseñar una unidad separada de prueba de identidad/atomicidad del snapshot, con rutas y guards propios. Obligatorios: layout SQL15/16 real, cinco DB reales por lado, WAL con transacciones no checkpointed, ausencia de sidecar mutations de source, source/target generation identity y J1/J14/J15 binding; commit canónico y prueba de no writer no cooperativo. PROHIBIDO fabricar un lease/capability o abrir C4J1.

## B5 — NO-GO
Ningún READY/runtime C1C1 sin evidencia de lectura física non-mutating bajo dueño correcto y sin resolver races interprocesales. No concede SQL16 ACTIVE, PRE/POST, Apply, V2 productiva ni Android.
