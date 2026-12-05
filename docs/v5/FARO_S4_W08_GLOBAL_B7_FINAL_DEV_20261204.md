# W08 · Proyección móvil anual · Cierre integral DEV

## B7
GLOBAL PASS DEV aislado. Código b5dacf90ae7e8f7022c94ca0a5fcd056a0253b28, CI 47470859516 SUCCESS, guardia 47470859500 SUCCESS, XML originales 15912220660, ZIP SHA-256 `d922bcb8c377a2fd50065ef9f2703c53bf7b2adf8aedb97f86c4e04e4e642218`. 10 pruebas JVM del motor, 5 de SQLite/Finance9 y 1 de end-to-end Android API35; 16/16, cero fallos/errores/skips. Artefacto contiene badging y digest reportado del APK DEV `9620c2b9e55f46dd8c5a37cdeef0d34a3a0d38b8f69722ad611ef25df6365370` (APK no adjunto).
- TEST-ar.com.faro.v5.owner.finance.api.W08BalanceProjectionTest.xml SHA-256 `81878315e91f14499399b67e62448c6d4677229c39de25e31e3b26f44a6ff34b` (10)
- TEST-test(AVD) - 15-_app-.xml SHA-256 `d1c94ae3860ae0faab26a1dd19d41c6150a8fc492468d6983116b5efdec28803` (1)
- TEST-ar.com.faro.v5.store.reality.RealityFinance9CommitmentLifecycleTest.xml SHA-256 `9846b1881f425a73df5fd82607dd0e3221c22af22fe9ef4a77cce3dd4c6a9ef9` (5)

- A: 12 meses civiles, histórico y M0 al corte, cierre estimado separado, compromiso/simulación no son cash; desconocido no es cero y rojo sólo bajo cero. Caso nuevo: egreso real del día de apertura, registrado después de confirmarla, se admite con fecha a medianoche local; antes de confirmación/otro día no.
- B: snapshot Finance9 único, sin efectos ni nuevos receipts, no cruza divisas, no duplica pago/cuota. M+7/M+12/M+36 conservados; cuenta sin atribución no se inventa.
- C/E: interfaz dentro de Finanzas en UID DEV, detalle móvil y accesible, 48dp, fuente 200%, 360dp y revocación al salir, formato y corte reales. APK: un launcher DEV, permisos de red y dispatch prohibidos ausentes. No se probó TalkBack hablado, equipo físico ni producción.
- H3: 10/10 dirigidas aparte, CI 47466597629 y artefacto 15908863680, excluye repetir la matriz histórica. H4 sólo propuesta: docs/v5/FARO_W08_H4_REQUIRED_CHECKS_READ_ONLY_20261204.md.

Límites: no sumar roots W01/W07 separados ni atribuir moneda/cuenta o importes de Matters sin origen autorizado. W05/W06/W07 certificados sin reabrirlos. main/V4.4 intactos, V2/SQL16 productivos, pagos reales, stock y Auto/Noche OFF. W09 únicamente READ_ONLY, sin permiso funcional. Exigir guardia de este checkpoint y writer remoto RELEASED antes de informar el cierre.
