# Asuntos M4B1 · RED_FIX CI exact1 NO READY
Base 7313f360eedc2032d0801173398283caeef3bb82, guard 51606829409 SUCCESS, code d266dbb30b820b3d7b2ef5aff56fc6d6ee43e3c4, code guard 51606794660 SUCCESS. Writer RELEASED4837. CI 51606790772 job 159508804625 FAIL en Verify scoped use of exact READY antes de Gradle. Log original: jq exige last_code_review.result RED_FIX y sha 3ad4cab05f387aec1ebcd53a09322cbf08b2e037 (M4A), aunque parent READY a24a4e1c82726c7f3ce1448facb33197e275ef37 correspondía a M4A PASS 25f4a1f5a3a0b324e65b9a309258bd4ee5468989. Exit1, sin compilación ni XML ejecutados. Upload sin archivos porque d14-evidence aún no existía; no inventar artefactos.
## B1
Conservar alcance M4B1 exact16 aprobado Sentinel_42fc2a9c30648191982697bb1de1e1e5. Sólo reparación de CI, código Kotlin sin cambios.
## B2
Parent READY y local gate exact16 PASS, código guard SUCCESS; causa de CI es predicado heredado errado, no defecto funcional verificado. Workflow original blob 28c65bc6179a70e0f700c0d3c169d999e2171634. W05 SQL13 51606795250 fallo infraestructura HTTP429; W05 A2D1B 51606795833 antiguo exact8 no aplica al nuevo permiso, ambos sin pruebas originales, no convertir en PASS.
## B3
No omitir predicado: actualizar ambas verificaciones a READY exact1 y last_code_review RED_FIX del SHA real d266dbb30b820b3d7b2ef5aff56fc6d6ee43e3c4. Exigir diff exacto del único workflow, preflight real, provenance SHA actual y todas las pruebas/artefactos sin relajar. Inicializar d14-evidence y registrar SHA/predicado/permiso no sensible antes de jq para conservar evidencia si falla. No cancelar históricos ni repetir código.
## B4
Única ruta literal: .github/workflows/faro-v5-product-first-asuntos-m4b1-create-android.yml
## B5
GO sólo guard D0 + READY separado exact1 + preflight y writer CAS. Ejecutar 5 JVM + 7 Android API35 originales con mismos métodos, confirmar código funcional idéntico por diff. Mantener fuente100/200, hashes APK, guard y XML; B7 pendiente. Si nuevo fallo, investigar logs, no repetir ciegamente. Sin producción ni G15. 
## B7
RED_FIX: CI failed before compilation; original log above; no test PASS.
