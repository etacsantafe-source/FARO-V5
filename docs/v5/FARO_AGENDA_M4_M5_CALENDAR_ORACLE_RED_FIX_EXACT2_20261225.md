# Agenda M4/M5 — RED_FIX exact2: calendario de Cocina

## B7 RED_FIX
CI 51860076096 SHA adfa9367e5c8ec56021a0e57ef03f15ed2671434 guard 51860076215 SUCCESS, WAIT guard 51860370677 SUCCESS. Original ZIP 17878535153 SHA256 225620bed802706fca41d7a24ccd6554ff8864bbef94ae3dc8f6d738697fe489, XML 14+6 pasa sin error. ZIP 17877489788 SHA256 c47d865fe36ed8342f63eb15e75aa1179c08d53072f51dd11e56e31bc86a2bfd, XML 9b9000e51fa7d23a3a4f80af8615b29dc6e10e076c4a637fb6a21c4c3f06cf34; ZIP 17877219990 SHA256 4e2239398272a985327ea2b5ed72ef9d54794993ca8cf8e88dbb8669ea4f3940, XML a1106a65f89b457c44500e7721807179e92637646a4ad94b72b182731c04d644. Ambos t01 timeout line39; m02/m03 NOT_RUN. CRC ZIP OK; screenshots y semantics originales verificadas. No PASS Android.

## B1
La Agenda filtra correctamente por fecha civil escogida. El exportador seedProductKitchenRead siembra dos menús para UTC hoy+1 y +2 (m4a-plan-0/1), no hoy. t01 consultó origen auténtico y scope pero esperó el título en fecha hoy 25/12. El plazo del ticket expiró después del timeout. No se debe alterar revocación ni ampliar alcance.

## B2
Prueba el calendario real: buscar día con punto auténtico únicamente cuando Cocina es la única fuente consultada; elegir fecha marcada en la semana actual o siguiente (si cambia semana reconsulta explícita), exigir fila m4a-plan-0/1 y título exacto en ese día. Si no hay punto o fila, falla. Mantener comprobaciones independencia/revocación y todos los casos originales. No se cambia runtime.

## B3
Reutiliza contrato y evidencias D0 exact13, exportador fixture certificado, selección civil, Compose semantics unmerged para puntos dentro de tabs. No inventar datos.

## B4
Rutas literales, subconjunto exact13 originalmente autorizado:
- v5/app/src/productFirstG0AndroidTest/kotlin/ar/com/faro/v5/app/S4AgendaM4M5ProductAndroidTest.kt
- .github/workflows/faro-v5-product-first-agenda-m4-m5-android.yml
Workflow sólo scope RED_FIX del SHA fallido; mismos jobs, oráculos y artefactos.

## B5
GO acotado condicionado guardia, READY, preflight y CAS. Verificar 20 JVM y 6 Android API35, 24 PNG originales; no ocultar fallos ni cambiar permisos o plazo. Conserva evidencia roja. M6 pendiente. Tras Agenda, Ajustes, auditoría independiente de capacidades contra catálogos W00–W11/P0 y rutas DEV con Sol Alta READ_ONLY (decisión Diego 25/12), y sólo después Inicio. No iniciar G15, W11, entorno productivo ni Work/Codex.
