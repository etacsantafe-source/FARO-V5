# FARO V5 — B3C3C1C1C0 B7 RED_FIX2: workflow preflight scope exacto

Fecha 2026-12-01. Código afectado `a712a983f517ed78677c5dca2c4d1aad1b776435`, unidad `S4_W05_A3_B3C3C1C1C0_CROSS_DB_EPOCH_TEST_ONLY`. **B7 RED_FIX, no PASS**. Código de producción y owner Maintenance siguen NO-GO.

## B1 — diagnóstico evidencia real
El RED_FIX1 (binding de cleanup) se publicó en `a712a983f517ed78677c5dca2c4d1aad1b776435` para una sola ruta TEST_ONLY con permiso READY exact1 del padre `10e19ca67eb8020b6e82aef080427470862aca2f`, guard `46721972785` SUCCESS. La CI `46721972825` fue **FAILURE antes de ejecutar las 6 pruebas**: job `142909542581`, etapa `Enforce parent READY exact two paths and gate` falló porque el YAML continuaba exigiendo `last_code_review.result=PASS`, `git diff ... wc -l == 2` y pasaba ambas rutas a `faro-protocol-gate.py --mode preflight`. El permiso parental correcto es RED_FIX de la MISMA unidad y exact1: ese control rígido contradice el protocolo, no autoriza corregir más rutas de código. NO declarar XML6 PASS. La CI original `46721078245` ya mostró antes ERROR6 en setUp, corregido bajo RED_FIX1; falta ejercitar las pruebas reales.

## B2 — comparación y reutilización
Reutilizar `scripts/quality/faro-protocol-gate.py`, que ya obliga a `READY`, rutas exactas, B1–B5 y permite `RED_FIX` exclusivamente de la misma unidad. No modificarlo. V4.4 no aporta gates GitHub. No repetir C1C0/C1C1B tests ni sus B7.

## B3 — opciones
A) exigir dos rutas aunque el permiso sea exact1: DESCARTAR, crea falso negativo y presión para ampliar permiso. B) omitir preflight: DESCARTAR (violación). C) tomar del permiso parental READY la cardinalidad real de `paths`, verificar cada ruta diff como miembro y pasar a preflight **solo esas rutas**, además comprobar `last_code_review.result=PASS` O `RED_FIX` del mismo `unit_id`: ELEGIR. D) agregar excepciones hardcodeadas RED_FIX1: DESCARTAR, no escala a correcciones de igual unidad.

## B4 — delta exacto
Ruta única permitida posterior:
`.github/workflows/faro-v5-s4-w05-a3-b3c3c1c1c0-cross-db-epoch-test.yml`.
Reemplazar rígido `last_code_review.result PASS`, `wc -l=2` y dos argumentos estáticos por un preflight dinámico de la lista `git diff --name-only HEAD^ HEAD` contra `git show HEAD^:docs/v5/FARO_PROTOCOL_WORK_PERMIT.json`, rechazando cero archivos y cualquier path extra; validar RED_FIX solo con mismo unit_id. Mantener step de seis casos sin modificar script, XML verifier 6/6, artifact. Commit funcional con FARO-UNIT exacto. CI y guard del SHA nuevo obligatorios.

## B5 — adversarial GO condicionado
GO únicamente para corrección de **una ruta de workflow** después de guard documental SUCCESS y permiso READY exact1 independiente. No debilitar guardia; no aceptar PASS de la CI fallida, no saltear preflight, no eliminar evidencia RED_FIX. Si nuevo YAML corre y tests fallan, auditar la nueva hipótesis en B2/B3/B5 antes de otra corrección. Maintenance runtime, writer owners, SQL16 ACTIVE, PRE/POST, pagos, stock real, Apply, V2 productiva y Auto/Noche continúan NO-GO.

## B6 — pendiente
No cambiar funcional hasta nueva guardia y READY. Ya liberado writer de RED_FIX1.

## B7 — RED_FIX por preflight de CI
`46721972825` FAILURE, preflight viejo rígido, no XML. `46721972785` guard SUCCESS. El registro del código `a712a983f517ed78677c5dca2c4d1aad1b776435` se marca `RED_FIX` de la misma unidad y se consume permiso previo BLOCKED hasta nueva guardia/READY exact1. Esto no invalida pruebas anteriores ajenas a esta unidad.
