# A3A1C0 · Proyección autenticada V13 a SQL15 STAGED en DEV

Unidad `S4_W05_A3A1C0_V13_AUTHENTICATED_BASE_REPLAY_DEV`. Baseline `d2591a2da009d9271ca2140daac7b68c6c2ee853`. A3A1B B7 PASS con 22/22 XML originales y guardia de cierre 46197853749 SUCCESS.

## B1 — Evidencia

El replay V12 ya restaura y comprueba cinco stores y SQL15. Empieza a partir del sobre FAROBAK2 autenticado, conserva el ciphertext en la proyección V10 y usa el pin junto al lease de escritura. La entrada pública de ese replay exige V12. V13 contiene V12 y añade generación y secuencia de origen autenticadas.

## B2 — Reutilización

Mantener el lector V12 y el replay verificado existente. Agregar una fábrica V13 que deriva sus proyecciones del mismo descifrado, copia los bytes para protegerlos de mutación externa y conserva el ciphertext V13 en el pin. Reutilizar el mismo lease, los checks del stage, el verificador de planes de Workspace y la comprobación tipada SQL15.

## B3 — Decisión

Aplicar primero una unidad acotada para probar reconstrucción y pin de los cinco stores en SQL15 STAGED. El readback SQL16 y el cutover exigen rutas adicionales en Reality, Finance, el grafo y tickets. El puente acepta exclusivamente origen y secuencia autenticados iguales al ACTIVE esperado. El puerto STAGED existente vuelve a comprobar el ACTIVE vivo. El success de este puente certifica sólo la base SQL15. El restore de las filas Cocina se autoriza después con su propio alcance.

## B4 — Rutas exactas

- `v5/store/generation/src/main/kotlin/ar/com/faro/v5/generation/FaroV5Household13V10StagedReplay.kt`
- `v5/store/generation/src/main/kotlin/ar/com/faro/v5/generation/FaroV5Household15V12StagedReplay.kt`
- `v5/store/generation/src/test/kotlin/ar/com/faro/v5/generation/FaroV5Household15V12StagedReplayTest.kt`
- `.github/workflows/faro-v5-s4-w05-a3a1c0-v13-base-replay.yml`

Entrega de DEV aislado. Puntero ACTIVE, Cocina, Stock/Apply, V2 productiva, pagos, Auto/Noche, Android y APK quedan fuera del alcance funcional. Se conserva el delta A3A1C original para la aceptación completa de SQL16.

## B5 — Pruebas y puertas

1. V13 auténtico reconstruye SQL15 sellado con los cinco stores vía el replay existente. Comprobar SQL15, ledger, original y puntero intactos, pin del V13 original, segundo replay idempotente y rechazo de resellado V13/V12.
2. Rechazar secuencia ABA y otra generación, bytes adulterados o clave incorrecta antes de tocar el target. Comprobar esquema de origen del target, ausencia de pin y control del puntero.
3. Interrumpir después de migración de base SQL15 y retomar con el mismo ciphertext. Un ciphertext nuevo sobre el mismo snapshot debe fallar por conflicto de identidad.
4. CI JVM del SHA exacto con XML original del puente y regresión de replay V12. Los fixtures del puente prueban restore de base; la aceptación del cutover exige Review/Apply COMMITTED real, sin fixture de ticket COMPLETED.
5. Guardar B1–B5, esperar guardia SUCCESS, emitir READY exact4, verificar guardia y preflight antes de código. V2 productiva, stock real, pagos y Auto/Noche OFF.
