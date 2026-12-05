# FARO V5 · G1B1 · H11 autorización y switch DEV, ambos perfiles
Unidad `S4_W05_A3_P1_G1B1_H11_TWO_PROFILE_CUTOVER_AUTH_AND_SWITCH_LEASE_DEV`; base `88d887ccd36376baf353dc795f77de41de70fea7`; requiere B7 previo.
## B1 — alcance real
Cuatro owners H11 en dos perfiles: autorización/restauración staged y ejecución/recovery separados. Cada uno adquiere canal crudo al mismo lock; no valida identidad común. Los dos authorizers mutan ticket/journal en bordes before/after callbacks. Los dos journaled cutovers delegan pointer/journal/replay al coordinador y consumen callbacks de soporte/health. A diferencia de H12/H13, aquí el health permanece sealed y no monta un grafo ACTIVE prestado. Los lectores H11 ya certificados no se modifican.
## B2 — reuso
Reusar FileDevRootLease/FaroV5DevCutoverLeaseFence y la preservación tipada de cierres inciertos. Mantener la separación de tickets legacy/Evidence2, bootstrap, prueba de authorizer y callback DEV. V4.4 no aporta contrato equivalente.
## B3 — solución
Un lease a la vez para los cuatro owners, sin mantenerlo entre el cierre del authorizer y una adquisición de switch ni prestarlo a un tercero. Validar identidad antes/después de creación/updates de ticket y journal y de hooks. Fences de pointer, journal y replay durante switch, rollback y recovery. Preservar condiciones específicas de conflicto con el otro ticket y el orden de confirmaciones/staging. Propagar errores de cierre nativo incluso si suprimidos antes de reinterpretarlos como health false. Si root cambia, bloquear mutaciones posteriores y retener cuando no haya cierre/identidad segura. No cambiar callbacks legacy, estado material accepted ni formato de archivos.
## B4 — exact9
- `v5/store/generation/src/main/kotlin/ar/com/faro/v5/generation/FaroV5Household11DevCutoverAuthorization.kt`
- `v5/store/generation/src/main/kotlin/ar/com/faro/v5/generation/FaroV5Household11Evidence2DevCutoverAuthorization.kt`
- `v5/store/generation/src/main/kotlin/ar/com/faro/v5/generation/FaroV5Household11DevJournaledCutover.kt`
- `v5/store/generation/src/main/kotlin/ar/com/faro/v5/generation/FaroV5Household11Evidence2DevJournaledCutover.kt`
- `v5/store/generation/src/test/kotlin/ar/com/faro/v5/generation/FaroV5Household11DevCutoverAuthorizationTest.kt`
- `v5/store/generation/src/test/kotlin/ar/com/faro/v5/generation/FaroV5Household11Evidence2DevCutoverAuthorizationTest.kt`
- `v5/store/generation/src/test/kotlin/ar/com/faro/v5/generation/FaroV5Household11DevJournaledCutoverTest.kt`
- `v5/store/generation/src/test/kotlin/ar/com/faro/v5/generation/FaroV5Household11Evidence2DevJournaledCutoverTest.kt`
- `.github/workflows/faro-v5-s4-w05-a3-p1-g1b1-h11-auth-switch-lease.yml`
Java21: suites authorizers 9+9, journaled 9+11, total 38 XML originales (34 regresiones + 4 negativas). Nuevo legacy auth: pérdida de identidad tras ticket bloquea journal y CAS; typed auth: pérdida tras PREPARING no permite STAGED; legacy switch: cierre incierto suprimido en health no mueve de vuelta ni habilita writes; typed switch: pérdida tras publicación de pointer no avanza journal ni replay. Cero fallos/errores/skips. Interprocess y Android fuera del scope.
## B5 — GO condicional
Sólo owners DEV en estas rutas, después de guardia documental y READY separado. No activar selector común, API35, G2–G5 ni SQL16 ACTIVE, V2 productiva, pagos, stock real o Auto/Noche. No computar cierre global antes de evidencia.
