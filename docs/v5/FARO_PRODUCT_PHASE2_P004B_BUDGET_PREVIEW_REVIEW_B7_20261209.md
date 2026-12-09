# Producto Primero · P0-04B · Review de presupuesto de prueba en Finanzas

## B7
PASS acotado DEV. Código final `b0b02161fbbc4a9662a96381a57eeddf080bc10d`: guardia 48410050527 SUCCESS y READY RED_FIX exact4 guardia 48409752704 SUCCESS. Primer código 90de2a5c44b2a23fa0ec9ee3a258dadbce19075a, READY exact8 guardia 48407470195. CI inicial 48407835291: 2 JVM PASS y Android falló antes de abrir presupuesto; no certificada. Corrección: navegar con selección canónica cargada y verificar superficie; descartar también la confirmada para no dejar el Chat bloqueado por una Review que jamás se ejecutará.

CI dirigida 48410050115 SUCCESS. [ZIP original](https://github.com/etacsantafe-source/FARO-V5/actions/runs/48410050115/artifacts/16337118314), SHA-256 `7578873c174ab585b997ae8890086c4b6cafebc520e3268d9cc53a4dd7e1386d`. APK DEV `6575c6c0bfa76999011fc6e2b7b5a9d1f2e800fdba71df4f98a091c0b6a857ee`, launcher único ProductFirst, sin INTERNET; sin ANR/crash FARO. Los dos XML originales corresponden al SHA final:
- TEST-test(AVD) - 15-_app-.xml `17613974dda427a3ba888ae60f2a0f6b0be8a5204866bace59c526276748a3de`
- TEST-ar.com.faro.v5.workspace.WorkspacePlanReviewT2Test.xml `b61472bd1ae86c943e51b02b1029b7dbe2a1513193d9a4c7992a3a42c9e3738f`

- 2 JVM SQLite: revocación justo antes de COMMIT restaura estado e idempotencia; A→B→A invalida revisión vieja.
- 1 Android API35 a fuente 200%: flujo de Finanzas con dos conversaciones reales en Workspace, gesto explícito y doble pulsación sin duplicado, no se puede confirmar después de cambiar selección o perder foco, reanudación y recreación con reapertura explícita, confirmación y descarte de la misma Review, liberación de pendiente del Chat, ninguna transacción/recibo, Reality inalterada y copia Finance de lectura no instalada por la Review.
- Sin Apply ni operación financiera ejecutable; envelope sin binding y sin permisos de Finance. Sin Moto G15, producción o W11. P0-04 global sigue abierto.

P0-04C READ_ONLY: diseñar el primer presupuesto sintético ejecutable con autorización Finance separada y root SQL16 de escritura distinto; no promover ni reutilizar el envelope de prueba, ni reconciliar mediante reenvío de Apply.
