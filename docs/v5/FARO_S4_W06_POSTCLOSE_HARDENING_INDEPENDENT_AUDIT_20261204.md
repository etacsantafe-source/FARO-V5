# FARO V5 · S4 W06 · Auditoría independiente de endurecimiento posterior a B7
Fecha: 2026-12-04. Modo: READ_ONLY sobre código funcional; este documento NO habilita W07, V2 productivo ni ejecución de nuevos Apply.

## Base exacta
- Rama `work/s3-night-20261102`, cierre documental `7c717d5170ed6535cc85cb8525c63cd627ce364b`.
- Código W06 final `d17dc438f59fc8592928eba9bc2b5e2afb868e7e` (siete rutas exactas con preflight READY previo).
- CI física final DEV `47430932186` SUCCESS del SHA de código, guardia protocolo `47430932344` SUCCESS; guardia READY `47430699416` SUCCESS.
- Dos JUnit originales finales 2/2, ZIP `71e09932ecb381c4f772d24aa9c2ed2bb09bf1683952b5e7e0302caf44736c14`, artifact `15892673474`; matriz verificadora T01–T20 20/20, ZIP `a729436fb5fd4a71e08924364ba142b19691bc72885c62a3735a39c209a54155`, artifact `15893248571`.
- Los veinte T01–T20 son **filas de una matriz de evidencia certificada de casos originales históricos**, NO veinte pruebas físicas nuevas ejecutadas en el último run. El último run ejecutó dos JUnit nuevos y verificó los originales sin repetirlos.

## B1 · Evidencia e invariantes examinados
Se leyó el cierre B7, matriz final, workflow del último commit, fuentes `Sql16DevW06PinnedHost.kt`, `RealityW06Sql16AtomicAdmission.kt`, `RealityW06Sql16PinnedCore.kt`, `RealityStore.kt`, `RealityW06Sql16FinanceGrant.kt`, `RealityW06Sql16FinancePolicyOwner.kt`, `RealityW06Sql16ReviewedApply.kt`, tests DEV y verificador Python. Se verificaron por API las conclusiones de CI y guardia, las etapas exitosas de ambos trabajos del run, hashes ZIP reportados por GitHub y estado RELEASED del escritor de Dot.

Cobertura con evidencia: raíz SQL16 y witness con control de inode/lease, Review única, autoridades Household y Finance distintas, políticas y grants con epoch, reserva PREPARED, transacción SQLite única y receipt, rollback ante revocación tardía Finance y cuenta ausente, estado UNKNOWN sin replay, reconciliación idempotente y Undo DEV con autoridad propia. No se infirió aprobación productiva.

## B2 · Reutilización de lo ya certificado
No reejecutar el flujo funcional W06 ni volver a producir B7 originales: se conserva el código y su run exacto. Los detalles por T01–T20 se mantienen en `FARO_S4_W06_T01_T20_MATRIX_EVIDENCE_WORKING_20261204.json`; no se equiparan sus XML de auditoría con un JUnit vivo de veinte casos.

## B3 · Alternativas de endurecimiento y hallazgo H1
**H1 · reproducibilidad directa del verificador de matriz desde el HEAD de cierre (observación baja, no fallo de negocio)**. `scripts/v5/faro-w06-matrix-evidence.py` exige `state=READY_FOR_FINAL_W06_VALIDATION` y `remaining={T05_LATE,T18_ABSENT_ACCOUNT}`. El manifiesto final publicado ya usa `VERIFIED_GLOBAL_W06_DEV` y lista vacía. Por tanto ejecutar sin más el script con **el manifiesto final** falla en su validación de entrada; no demuestra fallo de T01–T20 ni permite alterar silenciosamente su origen.

Alternativa segura documentada, sin tocar código certificado: reproducir la auditoría original **desde el commit de código exacto**, que conserva el manifiesto de entrada como blob Git `c4d227800ab019abf45656a5ad41f5f24ee0d102`. El blob actual final es distinto (`16bf387e75f7e5356c219ebd165f7ba33caa6886`) por el sellado de cierre. La API GitHub confirma ambos blobs y la CI atada al primero. Para reproducir con credenciales de solo lectura:
```bash
git checkout --detach d17dc438f59fc8592928eba9bc2b5e2afb868e7e
test "$(git hash-object docs/v5/FARO_S4_W06_T01_T20_MATRIX_EVIDENCE_WORKING_20261204.json)" = c4d227800ab019abf45656a5ad41f5f24ee0d102
# Extraer el JUnit original artifact 15892673474 del run 47430932186, validar su digest, y pasar esa ruta a --local-xml.
python3 scripts/v5/faro-w06-matrix-evidence.py --head d17dc438f59fc8592928eba9bc2b5e2afb868e7e --manifest docs/v5/FARO_S4_W06_T01_T20_MATRIX_EVIDENCE_WORKING_20261204.json --local-xml /ruta/TEST-original.xml --output /tmp/w06-replay.xml
```
Este procedimiento está **documentado y anclado**; NO se dice que fue reejecutado aquí ni que se modificó el script. Un helper de replay sobre el manifiesto final puede ser trabajo posterior, sólo con su B1–B5/READY propios si se modifica `scripts/v5/**`.

## B4 · Auditoría adversarial del alcance
- **Control de revocación:** el bloqueo síncrono del administrador y la exclusión interproceso están comprobados en sus casos definidos; NO existe prueba general de cancelación asíncrona entre hilos arbitrarios. No prometerla como garantía nueva.
- **Reloj:** la vigencia comprueba `issuedAt ≤ now < expiresAt` y la policy en SQLite, pero no se certificó un contrato productivo de reloj monotónico ante manipulación del reloj del sistema; requisito para promoción, no fallo demostrado de DEV.
- **Plataforma:** pruebas W06 en Linux JDK21/SDK de compilación; NO campaña Android física Moto G15. No extrapolar a Android real.
- **Separación de autoridad:** se inspeccionó que los intakes sólo generan propuestas, no emiten policy ni grants, y que cada COMMIT requiere finales Household+Finance y receipt exacto.

## B5 · Decisión de endurecimiento
**GO para mantener W06 CLOSED B7 DEV en su alcance original**, sin hallazgo crítico nuevo confirmado. **NO-GO para V2/SQL16 productivos, pagos, stock real, Android físico y W07 funcional**. H1 queda mitigado con procedimiento verificable por SHA inmutable pero el verificador no fue modificado; cancelación asincrónica y reloj monotónico quedan como límites de promoción, no como pruebas superadas. No hay justificación para reabrir veinte B7 ya certificados ni para publicar código sin READY nuevo.

## Publicación y continuidad
Esta auditoría es documental y diferencial: B6 funcional NOT_RUN, nueva CI funcional NOT_RUN, XML nuevos NOT_RUN. No se altera `FARO_PROTOCOL_WORK_PERMIT.json`: sigue BLOCKED sin rutas. Al finalizar, comprobar guardia del checkpoint documental, HEAD remoto y writer CAS RELEASED. W07 permanece READ_ONLY.