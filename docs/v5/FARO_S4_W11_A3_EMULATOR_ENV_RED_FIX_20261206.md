# W11-A3 · Configuración de ejecución del emulador (RED_FIX)
Unidad S4_W11_A3_EXACT_ARTIFACT_FOUR_OWNER_RESTART_DEV, fuente 89f70e8a95ee79544c245851d4c4bec76b86da87, guardia de código 47603132625 SUCCESS.

## B7 — RED_FIX, no PASS
CI 47603132772 FAILURE. Se verificó el input congelado de A2, pero ambas pruebas quedaron ERROR durante setup con KeyError: FARO_W11_A3_APK. [ZIP original 15968336629](https://github.com/etacsantafe-source/FARO-V5/actions/runs/47603132772/artifacts/15968336629) descargado SHA256 1a6a54271a0e68be081b027637a7bfb7e8bc1dac819cf60511c7a87479546ef1. JUnit original 136c766f725b29c2a34036c0c01bf42a367c652b2bfe4e5585197712e1c473c7: 2 casos, 2 errores, 0 casos ejecutados en la APK, 0 PASS. No se comprobó proceso, recibos, teclado ni permisos en A3. APK coexistente A2, su hash y B7 siguen intactos.

## B1–B5 diferencial
B1: SHA, guardia y original arriba. B2: conservar harness y artefacto exactos. B3: el action del emulador ejecuta líneas como comandos de shell separados; un export de una línea no alcanza al proceso de otra (logs efectivos de esta ejecución). B4: pasar FARO_W11_A3_APK inline al proceso pytest con el mismo path pre-verificado y probar que el workflow RED_FIX respeta READY sólo para su propia ruta. B5: no fallback a un APK por buscar archivos; no relajar hash ni verificación JUnit. Mantener solamente .github/workflows/faro-v5-w11-a3-exact-artifact-restart-android.yml habilitada. Sin app, stocks, QA física ni cambio del B7 anterior.
