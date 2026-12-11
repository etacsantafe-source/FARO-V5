# FARO V5 UX02-R1 · B7 RED_FIX2 · preflight de cardinalidad de rutas
2026-12-11 · rama `work/s3-night-20261102` · unidad `S4_PRODUCT_FIRST_UX02_R1_FINANCE_READ_VISUAL_DEV`.
Código test/workflow SHA `a3e827d446c67be7d5c846580ac4035c4000222e` con READY padre `8ac58afe4ad892ca8d2f034db4299b0056db94eb`.
**B7 RED_FIX/STOP.** No B7 PASS, ni aceptación funcional.

## B7 · Evidencia y dictamen

- [CI exacta 48796504300](https://github.com/etacsantafe-source/FARO-V5/actions/runs/48796504300): **FAILURE** a las 13:53 UTC antes del build, Android/API35 y F01–F08. El paso `Verify exact parent READY and scoped preflight` termina con `false` y exit 1 en el `jq -e` inicial. No XML nuevo, PNG ni APK nuevos. El job de upload indica 0 archivos.
- El permiso padre del commit está **READY** para la misma unidad con **dos rutas** (test + workflow) y B6 READY_TO_IMPLEMENT / B7 PENDING_FINAL_AUDIT; la condición literal del workflow `(.paths|length)==3` sólo admite tres, que era la autorización B6 original. La guardia previa del READY `48796193691` terminó SUCCESS. El workflow falla *antes* de ejecutar el preflight que ya admite hasta tres rutas.
- La evidencia Android anterior de `4dcdebe6` sigue **0/8 PASS, 8/8 FAIL en montaje** y regresión P003A NOT_RUN ([CI 48792721226](https://github.com/etacsantafe-source/FARO-V5/actions/runs/48792721226)). La corrección test `a3e827d446c67be7d5c846580ac4035c4000222e` todavía **NOT_RUN** debido al preflight; no adjudicarle resultados Android.

## B1 · Hallazgo verificable en código V5

La ruta `.github/workflows/faro-v5-ux02-finance-read-visual-android.yml` @blob `77c6d5699fae494f0a901876d9e5d4bec19705d5` compara `(.paths|length)==3`, pese a que el READY de RED_FIX1 autoriza dos caminos exactos, con `git diff --name-only` y el resto del preflight correctos.

## B2 · Diferencial contra último SHA

El commit `a3e827d446c67be7d5c846580ac4035c4000222e` cambió únicamente test y workflow, después de un READY separado; no cambió Finance, ACL, Apply ni motor. El error no es defecto Android ni financiero: ocurre en el `jq` anterior a compilación. Los archivos modificados siguen siendo dos de las tres rutas originales autorizadas.

## B3 · Solución proporcional

Cambiar **sólo** el predicado de cardinalidad de `==3` a `>=1 and <=3` (equivalente al alcance del gate), conservando las comprobaciones `status READY`, unit, B6/B7, igualdad exacta de rutas, preflight histórico y `source-sha`. No suprimir el preflight, permitir glob o relajar B7. La versión corregida debe seguir fallando si el diff contiene cuarta ruta o el permiso no es READY.

## B4 · Ruta exacta y alcance

Única ruta candidata dentro de la autorización humana preexistente de UX02-R1:
`.github/workflows/faro-v5-ux02-finance-read-visual-android.yml`.
Ningún cambio en app, test, motor, host, owners, permisos de datos, G15, W11, producción ni Auto/Noche.
Esta ficha es **NO_READY**. Exige guardia SUCCESS del checkpoint documental + writer CAS y READY documental nuevo de una ruta antes del cambio de workflow.

## B5 · Evidencia y pruebas exigidas

Después de corregir la ruta YAML ejecutar el preflight exacto en GitHub sobre permiso **READY** de un archivo, ver `SUCCESS` para gate y luego Android API35: F01–F08 + P003A impactada y cuatro PNG originales (no archivos de texto), hashes, 200%, offline, APK sin INTERNET. XML original rojo anterior se preserva. Si el nuevo test sigue con fallo de montaje, STOP y documentar resultado exacto (ningún cambio fuera de las rutas aprobadas).

## Continuidad

Cerrar permiso anterior como `BLOCKED` sin rutas, registrar `last_code_review` RED_FIX de `a3e827d446c67be7d5c846580ac4035c4000222e`, actualizar puntero y liberar writer. Siguiente unidad de corrección sigue siendo **la misma UX02-R1**, no abre un módulo nuevo. No certificación visual ni instalación G15.
