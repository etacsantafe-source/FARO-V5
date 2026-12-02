# FARO V5 · S4 W05-A3 P1 G1B1 — paquete integral de limpieza de constructores Evidence DEV
Fecha: 2026-12-02. Rama `work/s3-night-20261102`. HEAD de fuente auditada: `59de0c821191b05fbd488fc2e026fe605252518c`.
Unidad de B6 propuesta: `S4_W05_A3_P1_G1B1_EVIDENCE_INIT_FAILURE_CLEANUP_DEV`. Objetivo: **corregir una ruta real de fuga ante inicialización fallida, con aceptación propia**, sin atribuirle el cierre físico global G1B.
Al publicarse este documento: **B1–B5 diferencial completo; B5 GO limitado a estas cuatro rutas, NO READY hasta guardia SUCCESS y permiso posterior; B6/B7 NO EJECUTADOS.**

## B1 — hechos del árbol y brecha exacta
1. `v5/evidence/src/main/kotlin/ar/com/faro/v5/evidence/WebEvidenceStore.kt` blob `06ca57aed311fc81445e43e9f26345f310fc1037`: constructor abre `driver.open(fileName)` a ~193, luego `init` ~211–218 llama `withMaterialAdmission` + `configure/initializeSchema` **sin catch que cierre la conexión** si una admisión o inicialización falla. `close()` ~560–564 usa synchronized(lock), cierra conexión y después marca `closed`.
2. `v5/evidence/src/main/kotlin/ar/com/faro/v5/evidence/CommercialEvidence.kt` blob `df75f0d53a792131bc638536e738aafae567b78a`: `driver.open` ~202; `init` ~251–261 valida flags y configura esquema bajo gate, sin catch/close de fallo parcial. `close()` ~771–775 cierra bajo lock y marca cerrado después.
3. `v5/evidence/src/test/kotlin/ar/com/faro/v5/evidence/EvidenceMaterialAdmissionT2Test.kt` blob `929aec50320b77366aa88cc0598c5d0fdc086f08` certifica mutaciones bajo gate, pero NO verifica cierre de handle cuando falla el **constructor**.
4. `v5/evidence/src/test/kotlin/ar/com/faro/v5/evidence/WebEvidenceStoreTest.kt` blob `93b818cd8a8d1e4b38da7e53318a65bdbdf681a4` y `CommercialEvidenceT2Test.kt` blob `aa8a45b5b747fa4f7d1e5d00c0649a22727364f9` cubren funcionalidades de Evidence que deben permanecer válidas.
5. Los tests previos de G1B1 `46817004833` (6/6 originales) y `46818517088` (7/7 originales) tienen B7 PASS acotados, NO repetir íntegros fuera de impacto. Última guardia global `46819086129` SUCCESS. Writer remoto RELEASED epoch 2670 antes de precocinar.
6. Diferencia de alcance: cerrar conexión tras falla Kotlin no demuestra por sí solo cierre físico completo con statements nativos pendientes. El driver Bundled SQLite 2.7.1 usa `sqlite3_close_v2` y puede diferir cierre hasta finalizar statements. El documento `FARO_S4_W05_A3_P1_G1B1_PHYSICAL_CLOSE_REMAINING_DELTA_20261202.md` mantiene **NO-GO global**. Además `driver.open` ocurre ANTES de `withMaterialAdmission`; denegar el gate puede haber creado un DB/sidecar: **NO prometer ausencia de efectos de filesystem**.

## B2 — reutilización sin repetir auditorías
Referenciar `FARO_S4_W05_A3_P1_G1B1_VERIFIED_CLOSE_FUNCTIONAL_DELTA_20261202.md` (blob `996372b76b4a8db261bd15d69eb65785db047029`), el diferencial físico (blob `6239885ef49006c2a57fbd1259ebc563534dfc02`) y la caracterización B7 `b00d5e58fcb2b2e07a13afd2c71c718e6a2f7f72`. No rehacer G1A, G1B0, WAL INTENT, liveness o SQL16 observador. V4.4 no aporta garantía de lifecycle multi-DB; conservar los mismos puertos Evidence y firmas públicas. La técnica de `try/catch` y `Throwable.addSuppressed` ya se usa en la base V5 para limpiar fallos de apertura (por ejemplo, `FaroV5V2CoreDevAuthority.kt`).

## B3 — alternativas
- **USAR:** `try/catch (failure: Throwable)` en `init` que siempre intenta `connection.close()`, agrega fallo de cleanup como `suppressed` sobre la causa primaria y relanza. No introducir permiso nuevo ni cambio de esquema.
- **ADAPTAR:** prueba de `SQLiteDriver` inyectable, con `SQLiteConnection` delegada que cuenta close y/o simula `close()` fallido; pruebas con BundledSQLite real sobre directorio temporal. Se evita duplicar la clase pública store.
- **DESCARTAR:** cambiar driver, agregar pool/thread, usar `/proc` para autorización, tratar `close()` sin error como comprobante del cierre nativo, mover IO a un segundo coordinator o convertir el cierre del grafo entero en esta unidad. Los wrappers de `SQLiteConnection` en tests **no** son autoridad de producción.

## B4 — paquete funcional acotado, cuatro rutas exactas
Rutas autorizables luego de la guardia de este documento:
1. `v5/evidence/src/main/kotlin/ar/com/faro/v5/evidence/WebEvidenceStore.kt`
2. `v5/evidence/src/main/kotlin/ar/com/faro/v5/evidence/CommercialEvidence.kt`
3. `v5/evidence/src/test/kotlin/ar/com/faro/v5/evidence/EvidenceConstructorCleanupT2Test.kt` (test nuevo, crear en B6)
4. `.github/workflows/faro-v5-s4-w05-a3-p1-g1b1-evidence-init-cleanup.yml` (CI dirigida nueva, crear en B6)

**Criterios binarios B7 por subcaso:**
- Web: falla de admisión del gate *después* de `driver.open`; se intenta cerrar exactamente una vez, sin ocultar rechazo, la raíz sigue cerrada lógicamente y no sale un store parcialmente disponible.
- Commercial: mismo caso de admisión denegada y caso de `require` inválido posterior a open. Recuperación sin fuga observable al reabrir archivo temporal.
- En ambos: con `SQLiteConnection.close()` inyectado que lanza, la excepción inicial se conserva y la de cleanup aparece una sola vez como `suppressed`. Un fallo de `driver.open` no tiene conexión que cerrar, tampoco debe producir doble-close.
- Ruta sana: abrir, escribir/leer según contrato existente, cerrar; regresiones de Evidence realmente afectadas.
- CI Java21 Linux `:evidence:test` con suite nueva + suites Evidence impactadas; no exigir recuentos inventados, pero verificar XML originales no vacíos, cero errors/failures/skips y nombres de suites exactos. Artefacto XML original y SHA, guardia SUCCESS y B7 registrado.
- No declarar **verified physical close**, ni liberar un host/lease por este patch. Nada sobre WAL/SHM puede usarse como evidencia de cierre. Si el driver sigue reteniendo recursos, **NO-GO global** se mantiene.

**Workflow:** `.github/workflows/faro-v5-s4-w05-a3-p1-g1b1-evidence-init-cleanup.yml` con filtro `FARO-UNIT:S4_W05_A3_P1_G1B1_EVIDENCE_INIT_FAILURE_CLEANUP_DEV`, preflight de todas las rutas sobre HEAD^, Java21 y SDK según workflows DEV vigentes, ejecución JVM directed y subida XML `if: always()`. La validación final compara `HEAD`/run/artefactos originales, no CI histórica de otro SHA.
**Higiene:** un commit B6 funcional coherente con `FARO-UNIT:S4_W05_A3_P1_G1B1_EVIDENCE_INIT_FAILURE_CLEANUP_DEV`, un permiso READY previo para las cuatro rutas, una guardia B7 final. No mezclar modificación de permiso con código. `main` intacta.

## B5 — revisión adversarial y decisión
**GO limitado** al saneamiento de constructor Evidence DEV en las cuatro rutas literales anteriores, con evidencia del SHA revisado, guardia documental PASS y READY exacto aparte. Cambios extra requieren nueva auditoría diferencial. Negativas: falla de gate luego de open, flags comerciales inválidos, close que lanza, doble-close, fallo previo en open, identidad de error primario, path de DB temporal y reabribilidad. No declarar cierre físico ni exclusión total por éxito de este paquete.
**NO-GO** para cierre global G1B, transferencia a Maintenance, SQL16 ACTIVE y G2–P6 hasta aceptar el resto de P1. **NO-GO** para modificar permisos de Apply/stock real/pagos o V2 productiva/Auto/Noche.
La unidad nueva no utiliza permisos productivos ni autoriza cambios de UI. No recontar B7 histórico.

## Cola inmediata posterior (sólo preparación, sin READY)
1. **P1/G1B1 cierre verificable integral**: cinco owners y el grafo; antes de autorizar transferencia, capturar y resolver el problema de `sqlite3_close_v2` con statement pendiente, documentar todos los temporales/format/health y probar retención de lease UNCERTAIN. Realizar B1–B5 diferencial contra HEAD después del paquete Evidence; seleccionar frontera mínima por owner, máximo 20 rutas incl. tests y CI. Evitar rehacer los 6/6 y 7/7.
2. **Hosts** Finance9, Household10–15, Android Core DEV: no liberar canal en finally si grafo/driver queda incierto; impedir operaciones nuevas, mantener referencia fuerte y exclusión. Probar dos procesos, dos gates, inode reemplazado, apertura parcial, timeout, Android API35/APK DEV.
3. **G2** epoch local de snapshot != epoch GitHub CAS; lifetime del owner + full pointer + lease/quiescence + ticket+INTENT; **G3** staging en copia privada: cinco DB, cada una con WAL y SHM opcionales (5 a 15 entradas, NO cifra fija de 10); metadata y hashes sin mutar original; **G4** adversariales; **G5** gate binario de integración.
4. **P2–P6** condicionados por P1, reutilizar B1–B5 antiguos por delta: SQL16 DEV, CRUD+planificador Cocina, preparados atómicos, UI accesible y pruebas API35/APK. No encender SQL16 ACTIVE antes de requisitos y autorización.
