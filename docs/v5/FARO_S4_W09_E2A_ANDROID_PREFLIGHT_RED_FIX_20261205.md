# W09 E2A · RED_FIX sólo workflow (aridad de rutas)
Unidad S4_W09_E2A_COMMERCIAL_SELECTED_RADAR_DEV; no nuevo alcance funcional.

## B7 — RED_FIX
Código 6d8b20d8b6c910479525b900de8afce0752f15f9, CI 47493346721 no llegó a Android, falló al verificar el permiso del padre y no produjo XML. El preflight local exact2 y el protocolo general aceptan el SHA. El workflow específico aún exige cuatro rutas READY incluso en RED_FIX: detuvo antes de compilar en el paso 3, no un fallo nuevo de la lógica. Las correcciones de tiempo y verificación de los dos grants aún NOT_RUN. No tocar el código Kotlin de nuevo en esta unidad hasta un resultado real.

## B1 — Evidencia
En .github/workflows/faro-v5-w09-e2a-commercial-radar-android.yml la aridad cuatro se verifica incondicionalmente; el READY padre 60ba25faa77b0ddca3bd997faf13e59c4d2ddd91 lista dos rutas exactas y B7 RED_FIX. El falso rechazo del runner es reproducible leyendo ese padre y la condición de shell.

## B2 — Reutilización
Mantener intactos job, Android API35 al 200%, prueba exacta y artefacto original. Reusar verificador 7 bloques y mostrar las rutas exactas inspeccionadas.

## B3 — Alternativa
No inflar el permiso de dos rutas para adaptarlo al número fijo, no editar guards globales. Como el job ya verifica cada ruta, exigir igualdad exacta entre rutas modificadas y las rutas literales de un READY no vacío; conservar cuatro exactas en el B6 inicial y admitir sólo un subconjunto literal de máximo cuatro en correcciones de esta misma unidad. Nunca glob.

## B4 — Ruta autorizable
- .github/workflows/faro-v5-w09-e2a-commercial-radar-android.yml

Verificar antes de Gradle el padre, ID exacto, B7 RED_FIX, cardinalidad 1..4 en la corrección y las cuatro rutas en el flujo original; exigir la misma lista ordenada de cambios y READY. No modificar el test, umbral, whitelist, manifest, guardia general ni loan. CI dirigida sobre SHA nuevo con código Kotlin idéntico al SHA anterior, XML original.

## B5 — Puerta
GO RED_FIX sólo este workflow exact1 después de guardia SUCCESS, READY separado y preflight. Si vuelve a dar fallo de lógica, tratarlo como fallo real y no declararlo de infraestructura. E1A B7 intacto; E1B queda preparado en lectura; W09/W10/W11 no cerrados.
