# P2 S1C — admisión de observación PRE/POST ligada a copia DEV
Unidad S4_W05_A3_P2_S1C_BOOTSTRAP_ADMISSION_DEV. Base 9f2d3ffdb54ed2e75424e1c2d8826d0d3a0be5ab; guard 47153581638. B7 docs/v5/FARO_S4_W05_A3_P2_S1B_AUTHENTICATED_BOOTSTRAP_IMAGE_B7_20261203.md.
## B1 — hueco
El sello inicial no demuestra el estado que siguió a la publicación. C4J1 original reabre el sobre V13 y depende del recibo físico operativo; la raíz P2 deniega escritores legacy. Esta unidad liga las SQLite realmente validadas (y sus bytes comprobados) a la fase durable estricta y al dueño DEV. No montar hosts ni confundir la evidencia con la inspección de un host productivo.
## B2 — reutilización
Namespace Linux, owner real y gate, lectura física del puntero, J1/INTENT, BootstrapTransitionPolicy y digest del bootstrap. V4.4 sólo UX.
## B3 — alternativas
Reutilizar Java Files/FileChannel y SQLite WAL auditados antes. ADAPTAR PRE con árbol inicial exacto y POST con sólo tres adiciones sobre el sello inicial: journal SWITCH_PREPARED, puntero N+1 y journal SWITCHED. DESCARTAR re-sellar después, admitir por fase/ID aislado o mutar dentro del callback. Modelo cooperativo; no protege de actor que falsee raíz y digest externo.
## B4 — rutas exactas
- v5/maintenance/src/main/kotlin/ar/com/faro/v5/maintenance/FileSql16DevRootLeaseOwner.kt
- v5/maintenance/src/main/kotlin/ar/com/faro/v5/maintenance/Sql16DevBootstrapImage.kt
- v5/maintenance/src/test/kotlin/ar/com/faro/v5/maintenance/Sql16DevOwnerOperationPhaseBindingT2Test.kt
- .github/workflows/faro-v5-p2-s1c-bootstrap-admission-directed.yml
Scope bajo lease real y gate, hilo y raíz exactos, operationId + origin completo + target + ticket/INTENT + phase y journal + fence sucesor ausente y no material writes. Revalidar antes/después y extinguir al salir; no devuelve permiso de escritura. El fixture prepara dos journal records y ejecuta anexión existente únicamente en copia para probar observación.
## B5 — GO acotado
Cuatro casos nuevos: PRE no se presta a POST ni a operación ajena y expira; POST sólo evolución canónica y rechaza entrada extra; raíz/digest erróneos; hilo ajeno y revocación. Cuatro regresiones de bootstrap afectado, ocho XML. Cualquier escritura posterior requiere un propietario de máquina de estados separada, S1D/S1E pendientes. No activar cutover real, host, journal mutante, SQL16 ACTIVE, producción, Apply, Noche o G15.
