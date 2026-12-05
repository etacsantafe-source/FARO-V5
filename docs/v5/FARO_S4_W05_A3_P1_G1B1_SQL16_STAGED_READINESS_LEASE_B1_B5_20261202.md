# FARO V5 · G1B1 · probe SQL16 STAGED, no ACTIVE
Unidad `S4_W05_A3_P1_G1B1_SQL16_STAGED_READINESS_SHARED_LEASE_DEV`, base `96dc0e7f6113a3ba6fff1c23aac422c13865c607`, sujeto a B7 previo.
## B1 — delta comprobado
El último canal crudo directo en FaroV5GenerationStoreGraph es `inspectSql16CandidateReadinessDevReadOnly` (C4J2R); sólo se llama desde su suite JVM. Debe exigir J1 VALIDATED, predecesor SQL15 COMPLETED, full pointer SQL15 y stage SQL16 sellado. Copia los cinco originales sin sidecars a directorio privado y abre sólo esa copia. Hoy adquiere FileChannel bajo READ y suelta incondicionalmente; cleanup de la copia sucede aun si el cierre SQLite no se puede demostrar. No confundir con la otra entrada ya certificada observeCanonicalUnderIntent, ni la ruta ACTIVE que sigue OFF.
## B2 — reuso
FileDevRootLease y cierre/quarantine según H15 one-shot, profiles/readback y fixture J1 existente; V4.4 no aporta equivalente.
## B3 — solución
Tomar lease antes de READ con gate concreto; revalidar durante copy y probe y liberar fuera de READ tras cierre de los handles y cleanup comprobados. Si una llamada nativa no retorna con cierre comprobado, conservar raíz y scratch; no borrar recursos de cierre incierto. En fallo de admisión antes de abrir, verificar/limpiar scratch desechable y liberar si identidad segura. Nunca tocar originales, cambiar pointer, ticket, replay ni activar SQL16. No convertir este staging sellado de prueba (cinco bases sin sidecar original) en G3 WAL snapshot de un origen vivo.
## B4 — exact3
- `v5/store/generation/src/main/kotlin/ar/com/faro/v5/generation/FaroV5GenerationStoreGraph.kt`
- `v5/store/generation/src/test/kotlin/ar/com/faro/v5/generation/FaroV5Household16WalReadinessTest.kt`
- `.github/workflows/faro-v5-s4-w05-a3-p1-g1b1-sql16-staged-readiness-lease.yml`
Java21 C4J2R 7 casos (5 previos + 2 nuevos); originales sin fallos/errores/skips. Probar exclusión de un segundo gate durante callback y reapertura tras cierre; reemplazo de identidad bajo lease revoca y retiene root sin selección, sidecars ni mutación de cinco originales. No native fault injection ni prueba interprocess.
## B5 — GO condicional
Scope sólo diagnóstico SQL16 STAGED en este helper JVM. READY separado después de guardia. Mantener selector, API35, G2–G5 y P1 global NO-GO por ahora. SQL16 ACTIVE, V2 productiva, pagos, stock real, Apply adicional y Auto/Noche OFF.
