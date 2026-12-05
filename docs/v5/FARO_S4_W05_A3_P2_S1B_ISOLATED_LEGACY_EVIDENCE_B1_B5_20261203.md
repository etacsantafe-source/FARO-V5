# P2 S1B: negar emisión heredada de J1, INTENT y recibo físico
Unidad S4_W05_A3_P2_S1B_ISOLATED_LEGACY_EVIDENCE_DEV. Código base b2e2ebc6a27fffebf2cad7fcb0a242767541049d, guard 47143764912 SUCCESS. B7 anterior en docs/v5/FARO_S4_W05_A3_P2_S1B_ISOLATED_CONTROL_WRITERS_B7_20261203.md.

## B1 — delta
C4J1 authorize publica ticket antes de intentar journal; FileSql16WalIntentLedger.prepareIntent publica INTENT propio; FileSql16WalPhysicalVerificationReceiptDev.publishOrVerify crea recibo propio. Ninguno alcanzaría necesariamente el guard de puntero, journal o replay fence, y podrían contaminar la raíz DEV antes de importar evidencias originales. Las rutas inspect sólo leen y no se modifican.

## B2 — reutilización
Reutilizar mismo detector de nombre reservado léxico/real y marker. En generación hace falta interfaz pública de sólo denegación, no exposición del allocator ni del lease. Sin cambios en codecs, ciclo histórico de cierre, evidence/receipts ordinarios ni V4.4 (referencia UX).

## B3 — investigación
Reutilizar revisión Java 21 Files/Path de la frontera del puntero sin cambio de hipótesis ni proveedor. ADAPTAR denegación antes de foreground/fence/lectura de respaldo; DESCARTAR esperar al fallo de journal tras emitir J1, extender el contrato booleano de admisión o sustituir certificados originales por struct de prueba. Mismo coste y dependencias; no exponer validación como permiso.

## B4 — rutas exactas
- v5/maintenance/src/main/kotlin/ar/com/faro/v5/maintenance/Sql16DevPointerRoot.kt
- v5/maintenance/src/main/kotlin/ar/com/faro/v5/maintenance/FileSql16WalIntentLedger.kt
- v5/store/generation/src/main/kotlin/ar/com/faro/v5/generation/FaroV5Household16Evidence2DevJournaledCutover.kt
- v5/store/generation/src/main/kotlin/ar/com/faro/v5/generation/FileSql16WalPhysicalVerificationReceiptDev.kt
- v5/store/generation/src/test/kotlin/ar/com/faro/v5/generation/Sql16DevLegacyEvidenceIsolationTest.kt
- .github/workflows/faro-v5-p2-s1b-isolated-legacy-evidence.yml
Guard compartido sin credenciales ni grants y aplicado en los tres publicadores. Tres pruebas nuevas de rechazo temprano, incluyendo callback no invocado y ausencia de salida, y tres regresiones reales de emisión J1, INTENT y recibo en raíz ordinaria. Verificar seis casos por SHA/XML exactos.

## B5 — GO acotado
Esta unidad únicamente niega mutaciones históricas de evidencia en raíz reservada; no promueve un snapshot a activo, no abre stores y no publica ninguna clase de recibo nuevo. No afirma bloquear binarios que no ejecutan estos guards. No cablear a host P2 ni modificar SQL16 ACTIVE, Apply, producción, stock, pagos, Noche o Moto G15. Siguiente dependencia material: copia autenticada con bootstrap durable propio, preservando J1/INTENT y hashes de los cinco stores; acceso original exclusivamente lectura.
