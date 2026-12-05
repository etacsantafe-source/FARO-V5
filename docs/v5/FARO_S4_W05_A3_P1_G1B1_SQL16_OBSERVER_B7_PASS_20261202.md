# FARO V5 · P1 G1B1 SQL16 DEV · Observador de Maintenance

## B7 — PASS acotado
Unidad `S4_W05_A3_P1_G1B1_SQL16_OBSERVER_ROOT_LEASE_DEV`, código `a033edc5b0f711bd880f073c6be91072f20d927f`. Guardia 46814011965 SUCCESS, CI 46814012039 SUCCESS. El observador usa el mismo lease físico que C4J1 e INTENT. La ruta que observa un árbol preexistente exige el lock existente y no crea archivos. La prueba nueva usa dos gates y comprueba rechazo de adquisición simultánea, recuperación de acceso tras cierre y árbol sin cambios.

Tres JUnit XML originales verificados, artefacto 15573140080, ZIP SHA-256 `57ad71be30bd403850d657395463b8b34f2ed54d6038648d82ce4842a7cebba7`.

- Sql16DevOwnerOperationPhaseBindingT2Test: 84/84, SHA-256 `1fd523b02535d0f4e118079db567f334c5ae2016fc49143bcbdda319d220e6ee`
- Sql16DevRootLeaseOwnerT2Test: 5/5, SHA-256 `b04de82b59d6fe78f40b59b4319dcc6e4a335bf78d87698cac4b457b83cbab4c`
- Sql16ExistingOwnerReadTreeT2Test: 10/10, SHA-256 `c579111c9060db718358b945d59c6b92f7fc4022ba0981ec26ec3e923efd0b03`
- Total 99/99, sin fallos, errores ni saltos. Un caso nuevo y regresiones de las rutas afectadas. El B7 C4J1/INTENT de 56/56 permanece registrado en `docs/v5/FARO_S4_W05_A3_P1_G1B1_SQL16_OWNED_BORROWED_B7_PASS_20261202.md` para su propio SHA.
- Sin certificación global de G1B1, Android API35 o P1. SQL16 ACTIVE, V2 productiva, pagos, stock real y Auto/Noche OFF.

## Frontera siguiente de P1, revalidada
- Finance9 `isCurrent` ya ejecuta `requireLive` dentro de `withMaterialWrite`. Los openers Household12–15 también toman el lado lectura. Adoptar el lease actual sin reordenar o desacoplar su chequeo físico del gate de escritura produciría un ascenso de lock no soportado. Preparar el contrato de liveness bajo lectura y probarlo antes de migrar Finance9 o Household.
- El grafo de generación descarta fallos de los cinco close y varios hosts sueltan el canal en finally. Para el traspaso a Maintenance se requiere cierre físico comprobable y retención de exclusión si queda incierto. Workspace puede marcarse cerrado antes de que falle el cierre de la conexión, así que repetir close y obtener retorno no alcanza como evidencia por sí solo.
- `FaroV5GenerationStoreGraph.kt` aparece como ruta de disparo en 41 workflows. El análisis encontró 19 con preflight de unidad histórica y sin condición FARO-UNIT visible en el job; el siguiente B5 debe confirmar qué rutas disparan rojos falsos y agrupar el cambio por fronteras de implementación dentro del máximo de 20. No atribuir fallos de esos jobs al runtime.
- Conservar el análisis G2/G3, el CAS full-pointer de P2 y la cadena CRUD/planificador/preparados/UI verificadas en el B7 anterior. G2–G5 y P2–P6 permanecen condicionados a cerrar G1B. Ninguna activación o nueva autorización de producción.
