# FARO V5 — B3A B7 RED_FIX1 / CI legacy D2A se ejecuta fuera de su unidad

Fecha 2026-11-30, rama `work/s3-night-20261102`, SHA evaluado `3ff8cd03856d2c66c173cd550aaf6c0db325d2a4`, unidad `S4_W05_A3A1C4J2S1B1D2B0B3A_EXISTING_OWNER_READ_TREE_DEV`.
**B7 RED_FIX1**, no B7 PASS aún: el código B3A y las 14 pruebas originales dieron GREEN, pero el workflow D2A antiguo fue activado por un archivo compartido y dio FALSE RED por exigir permiso histórico D2A. Corrección limitada a un workflow legado, sin cambios de código, test, permisos productivos ni repetición de las 14 pruebas certificadas en el SHA anterior.
B1–B5 integral de D2B0B3: `docs/v5/FARO_S4_W05_A3_A3A1C4J2S1B1D2B0B3_UNIFIED_DELTA_B1_B5_20261130.md` (blob `a643c19d96e15c71a669b34755326548d245a13f`).

## B1 — evidencia real e impacto por SHA
- Código B3A `3ff8cd03856d2c66c173cd550aaf6c0db325d2a4`: tres rutas exclusivas modificadas; owner `FileSql16DevRootLeaseOwner.kt` añade `acquireExistingReadTreeDevOnly`, sin CREATE; tests nuevos 9, suite antigua regresión 5, workflow B3A dirigido.
- Guardia obligatoria `46449646578` **SUCCESS** y CI **dedicada B3A** `46449647012` **SUCCESS**, JUnit original (9 new + 5 impacted D2A) 14/14, 0 errors, failures, skipped. Paso `Verify two original JUnit XMLs and exact 9 plus 5 cases` SUCCESS; artefacto original `15393127664`, ZIP SHA256 `7fbd303a732366a860e04283179bf4e32aed3491256f12ce85595bf5f785a80d`. Es hash ZIP, no XML raw.
- Workflow D2A `46449646455` **FAILURE** en paso `Verify previous RED_FIX READY exact1 workflow-only...`, antes de Java/test. Su YAML (blob `c0276246f1fb84179f96b9f93bd91df5a053fd71`) se dispara sobre cualquier cambio en `FileSql16DevRootLeaseOwner.kt`, pero requiere padre `unit_id = S4_W05_A3A1C4J2S1B1D2A_MAINTENANCE_ROOT_OWNER_FOUNDATION_DEV`, `READY` exact1 y diff exact1 (la reparación histórica de su propio workflow). En B3A el padre real era READY exact3 para **otra** unidad; el fallo **no fue regresión Kotlin**.
- Writer RELEASED epoch 2497, permiso de B3A READY exact3 aún no consumido; no escribir nueva funcionalidad hasta registrar B7 RED_FIX y guardia documental.

## B2 — no repetir certificaciones
Reutilizar 9/9 nuevos y 5/5 regresión **del SHA de código B3A**, ya examinados por CI 46449647012; no reejecutar D2A XML5 histórico por rutina. El workflow D2A es archivo de automatización perteneciente a D2A: corregir su ámbito de activación, no el código validado ni el sistema de permisos. V4.4 no interviene en el gate GitHub.

## B3 — decisión de encaminamiento
- DESCARTAR falsificar READY D2A, cambiar `unit_id` de B3A al de D2A o saltarse gate global: rompería trazabilidad.
- DESCARTAR ejecutar el suite D2A por segunda vez por tocar YAML; regresión ya se ejecutó dentro de B3A con XML original.
- **USAR** un guard job-level basado en la unidad exacta del commit: `if: contains(github.event.head_commit.message, 'FARO-UNIT:S4_W05_A3A1C4J2S1B1D2A_MAINTENANCE_ROOT_OWNER_FOUNDATION_DEV')`. Para otros `FARO-UNIT`, la guardia D2A debe estar marcada `skipped`; la guardia global `seven-block-evidence` revisa todos los cambios funcionales y el workflow independiente B3A cubre los tests sobre el owner. No equivale a certificar que D2A fue reensayado en otro SHA.
- Conservar pasos antiguos intactos cuando realmente se edita D2A bajo su permiso; no silenciar fallos de D2A ni declarar ejecución inexistente.

## B4 — rutas exactas y pruebas para corrección
Autorizar un `RED_FIX1` funcional **solo** en `.github/workflows/faro-v5-s4-w05-a3a1c4j2s1b1d2a-root-owner-foundation.yml`, dentro del mismo `unit_id` B3A, con nuevo permiso exact4: las tres rutas B3A originales más este workflow D2A. El commit de reparación debe cambiar exclusivamente una línea de condition job-level `if:`, sin tocar owner, test, CI B3A, guard central ni main.
Verificar en HEAD nuevo: guard `seven-block-evidence` SUCCESS; workflow D2A desencadenado por YAML modificado termina sin falsa CI roja, su job `skipped` explícitamente y NO se declara B7 de pruebas nuevas para ese SHA. Persistir metadatos de ejecución y utilizar CI B3A 14/14 del código inalterado.

## B5 — auditoría adversarial y GO diferencial
**GO CONDICIONAL únicamente para arreglo de enrutamiento de workflow**: un `if` sobre unidad exacta evita falso rojo; no permite pasar test negativo ocultándolo porque D2A original conserva validación completa cuando la unidad D2A real lo activa. Para B3A el CI dedicado del código ya demostró 14/14; no hay autoridad de Apply. STOP si se amplía scope a otros archivos, si se quita step D2A original, si el guard general falla, si workflow queda rojo o si se atribuyen pruebas nuevas a un job skipped.
**NO-GO global PRE/POST** inalterado: Ledger/C4J1 aún tienen constructor mutante, owners separados, ticket/INTENT/journal/target/5 stores sin lectura tipada owner-bound, no CAS no-replace ni Android.

## B7 — disposición del commit anterior y próximo cierre
La CI roja histórica `46449646455` impide declarar checkpoint limpio: **B7 RED_FIX1 del código SHA `3ff8cd03856d2c66c173cd550aaf6c0db325d2a4`**, no PASS aún. Conservar 14/14 PASS técnico, documentar scope exacto y guard B1–B5 nuevo antes de nuevo READY. El próximo commit funcional debe ser únicamente YAML D2A, con `FARO-UNIT:S4_W05_A3A1C4J2S1B1D2B0B3A_EXISTING_OWNER_READ_TREE_DEV`. Tras guard y workflow de routing verificados, emitir B7 PASS scoped de B3A y permiso BLOCKED; no dar READY para B3B/D2B1 por herencia.

V2 productiva, SQL16 ACTIVE, Apply, pagos, stock real, Auto/Noche, G15 OFF; main y V4.4 intactos.
