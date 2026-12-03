# FARO V5 — P2 SQL16 DEV · endurecimiento H1–H5 (B1–B5)
Fecha: 2026-12-03. Unidad: `S4_W05_A3_P2_HARDENING_H1_H4_TEST_ONLY`.
Estado previo: P2 S1A–S1E B7 PASS Linux/JDK21 DEV, SHA `249441d213e9b9872c62d4cfd66a9fd4245cf88e`, CI `47158757959` SUCCESS, XML originales 21/21; checkpoint `ec27fc91618e4bb303d49e474e580d309b67a9df` guardia `47159478003` SUCCESS. Alcance completamente DEV aislado.

## B1 — evidencia y huecos diferenciales
P2 ya acepta 5 bases por generación, 6 secciones Cocina, fila sólo WAL, 5 recibos, bootstrap autenticado, PRE/POST, cutover y rollback elegible, nuevas instancias de owner y crash real de pointer link. Existen pruebas `p2Bootstrap*`, `p2Admission*`, `p2Cutover*`, `p2LinkRecovery*`, `p2Final*`. No repetir las 21 certificadas.
Grietas NO probadas en la suite de aceptación integrada: (H1) sello privado suplantado por symlink; (H2) digest suministrado ajeno al resultado materializado; (H3) dos residuos temporales de puntero en raíz DEV; (H4) residuo de journal de crash sin permiso de limpieza/adopción. No afirmar defectos funcionales hasta ejecutar negativos. H5 guarda permisos, CI y writer. El código actual `Sql16DevBootstrapImage.kt` usa expectedSealSha256 externo al sello y NOFOLLOW_LINKS; `Sql16DevBootstrapCutover.kt` rechaza múltiples temporales y controla historial aditivo, pero falta aceptación dirigida independiente.

## B2 — comparación/reutilización
V4.4 aporta el principio de aplicación atómica/recibos/Undo, no implementación SQL16 ni autoridad para mutar. Reutilizar exclusivamente las primitivas de P2 ya cerradas, `Sql16DevOwnerOperationPhaseBindingT2Test` y directorios `@TempDir`. P1 H1–H5 y las 21 P2 existentes permanecen certificados, sin repetición ni desvíos Android.

## B3 — investigación de alternativas
USAR Java NIO Files/NOFOLLOW_LINKS, JUnit Jupiter y los helpers existentes. ADAPTAR pruebas de rechazo fail-closed que comparen `tree(original)` antes y después. DESCARTAR una suite completa o reabrir SQLite sobre originales por riesgo de tocar WAL/SHM; DESCARTAR sanear automáticamente temporales ajenos, asumir autenticidad sólo por nombre o crear contratos/productive hosts. Pruebas dirigidas en Linux/JDK21 evitan dependencias externas.

## B4 — diseño integral y rutas exactas
ÚNICA unidad B6 TEST_ONLY con exactamente dos rutas funcionales:
1. `v5/maintenance/src/test/kotlin/ar/com/faro/v5/maintenance/Sql16DevOwnerOperationPhaseBindingT2Test.kt`
2. `.github/workflows/faro-v5-p2-hardening-h1-h4-directed.yml`
Casos JUnit nuevos bajo prefijo `hardenP2`:
- H1 cambiar el sello de imagen DEV a symlink exterior: negar `requirePristine`, sin adoptar ni modificar originales.
- H2 sustituir el expectedSealSha256 in-memory de una imagen por un digest no correspondiente: negar revalidación, originales intactos.
- H3 agregar dos temporales de puntero bien formados al output de arranque: negar cutover sin borrarlos ni alterar originales.
- H4 agregar temporal de journal no autenticado: negar cutover, conservar el residuo para diagnóstico y originales intactos.
H5 CI propia por SHA, guardia del protocolo, XML de 4 casos 0 fallos/errores/skips, artefacto original y checksum independiente, B7 final, checkpoint y writer RELEASED remoto. Preflight de dos rutas antes de B6 y un solo commit funcional.

## B5 — auditoría adversarial y decisión
GO condicionado SOLO a TEST_ONLY tras guardia documental SUCCESS, READY exact2 y preflight vigente. STOP si SELLO/DIGEST falso es aceptado, temporales son adoptados/borrados, salida modifica originales, CI falla o faltan XML. **NO-GO** para SQL16 ACTIVE de usuario, Android, import/replay productivos, V2 productiva, Apply/pagos/stock real, Auto/Noche, G15, V4.4 o main. Ningún READY heredado del P2 previo: permiso anterior BLOCKED. El B7 de esta unidad sólo será PASS con artefactos comprobados; de lo contrario RED_FIX/BLOCKED sin declarar cierre.

## B6 y B7
PENDIENTES al publicar esta preauditoría; no atribuir PASS anticipado.
