# FARO V5 — Producción por paquetes integrales V1 (piloto A3)
Fecha 2026-12-01. Aprobación humana explícita en el chat: «Hacemos lo que propusiste». Base cf3a962a3110d56f09322f7a881f91b4a080361f. Alcance: método de desarrollo manual en rama aislada; no autorización funcional ni modificación de guardia.

## B1 — Evidencia y diagnóstico
- Guardia seven-block-evidence se dispara en cada push de la rama. Muestra de últimas 50 ejecuciones de Actions a la base observada (2026-12-01 16:20:03Z–19:43:28Z): 32 guardias (64%), 18 otros workflows (36%). No son porcentajes de tiempo o coste; no hay cronometraje histórico suficiente.
- scripts/quality/faro-protocol-gate.py permite una unidad con hasta 20 rutas preauditadas, un único FARO-UNIT y B1–B5 con marcadores y blobs exactos. Exige permiso READY en padre y disposición B7 PASS/RED_FIX del último commit funcional. No exige una unidad por función ni un workflow por prueba.
- AGENTS.md exige guardia documental previa, READY separado, CAS de writer por HEAD, y B7 antes del siguiente código. El contrato writer no permite conservar lease al cambiar HEAD. La cola Noche está STAGED sin autorización.
- G1A código cf3a962a3110d56f09322f7a881f91b4a080361f, guard 46729539622 SUCCESS y CI 46729539685 SUCCESS, artefacto 15532232428 listado. XML/manifest original aún NO auditado en este turno: B7 PENDING. No cambiar esa conclusión.

## B2 — Comparación y reutilización
V4.4 aporta UX, no una razón para sustituir el gate V5. No se verificó protocolo equivalente V4.4; esta reforma administrativa no modifica comportamiento de producto. Reusar el contrato integral D2 de 2026-11-30, las diez preauditorías A3, pruebas originales y todos los PASS acotados. No repetir B2/B3/B4 si la hipótesis, alcance, dependencias y blobs siguen válidos: referenciar con precisión y justificar delta. Mantener B1/B5 propios del paquete.

## B3 — Alternativas
A. Eliminar guardias/B7 o ampliar permisos a toda la rama: DESCARTAR.
B. Cambiar ahora scripts de gate/CAS, workflows de control o añadir otra capa administrativa: DESCARTAR para el piloto; el gate existente ya soporta paquetes.
C. Una unidad = un resultado verificable, con tareas relacionadas y una matriz B1–B7: USAR. La evidencia, rutas exactas, negativos y autoridad no se reducen.
D. Preparación paralela READ_ONLY mientras corre CI y publicación conjunta en siguiente ciclo: USAR. No concurrencia de escritores ni tareas programadas.
E. Aplicar una suite repetitiva por cada microcambio: DESCARTAR cuando el impacto no lo exige. Ejecutar todos los tests nuevos y afectados, no un subconjunto arbitrario.

## B4 — Método operativo desde este checkpoint documental, sujeto a guardia SUCCESS
1. Paquete coherente: objetivo de producto o infraestructura, entradas/salidas, dependencias, invariantes, máximo 20 rutas literales (sin glob), matriz de subcasos y pruebas. Separar sólo si una dependencia exige evidencia previa real, si hay distinto owner/autoridad, si el límite de rutas lo impide o si el riesgo es no separable. Subcasos no son permisos independientes automáticamente.
2. Un documento matriz por paquete, con B1–B5 integrales, referencias a blobs existentes y aceptación binaria por subcaso. Preparar en paralelo en solo lectura; incorporar cierre B7 anterior y preauditoría siguiente en UN commit documental, con permiso BLOCKED y puntero. Guardia SUCCESS previa.
3. Emitir READY separado exactamente para las rutas del paquete, evidencia B1–B5 y última disposición B7 legítima. Verificar guardia del READY. No heredar permiso, no permiso global, no mezclar control y código. Gate actual y límite de 20 se mantienen.
4. B6: preparar cambios y pruebas como un conjunto coherente; publicar un commit funcional único con FARO-UNIT exacto, tests nuevos, regresiones impactadas y workflow cuando necesario. CAS sobre HEAD exacto antes de cada commit; una adquisición por commit, liberar antes de CI. No retener writer para simular ahorro. Verificar preflight de todas las rutas.
5. B7: una CI agrupada con jobs por subcaso cuando proceda; no suprimir API35, APK, XML, logs o pruebas negativas exigidas. Verificar originales y SHA; cada aceptación debe pasar y registrar evidencia. Un fallo deja paquete abierto, documentar RED_FIX para misma unidad y reauditar delta antes de corregir; cambios de ruta/riesgo requieren nuevo permiso. Tras dos fallos de misma hipótesis revisar causa. No fabricar PASS ni sumar tests solapados.
6. Cierre B7 y próxima preauditoría se consolidan, sin afirmar PASS antes de recibir y examinar originales. Si el siguiente paquete no está listo, cerrar anterior sin esperar. Reconciliar HEAD/puntero/permiso/writer. Si hay fallo del guardia STOP. Cualquier tarea que detecte bloqueo de seguridad mantiene NO-GO.

### Cola piloto, sin permisos funcionales nuevos
P1 B3 restante: G1A B7 pendiente; G1B inventario cinco stores y exclusión Android real; G2 epoch de snapshot; G3 staging/copia/SQLite WAL; G4 negativas; G5 decisión de integración. G1B y G2–G4 se diseñan de forma integral, pero no ejecutar integración owner antes de la prueba de exclusión y las dependencias exigidas por el contrato C1C2. Agrupar sólo pruebas y cambios con B5 GO real y alcance verificable; si no se acredita, STOP.
P2 activación SQL16: D2B1/D2B2, S1B1/S1B2, S1C–S1E, con CAS full pointer, cinco escritores legacy, recovery y cutover DEV. No activar antes de precondiciones, no asumir que B3 equivale a activación.
P3 A3A2 + A3B0 recetas, CRUD y planificador de lectura.
P4 A3B1 + A3C0 preparación atómica y preparados/sobrantes.
P5 A3C1 interfaz accesible.
P6 A3D aceptación global DEV Android/API35/APK. G15 físico separado.
Para P3/P4 los dos grupos se pueden preparar juntos pero sólo implementar juntos si el contrato y dependencias permiten B7 conjunto; de otro modo unidades acotadas. La lista es roadmap, no un READY ni un cierre.

### Métricas por paquete (una fila en la misma matriz, no un documento extra)
Registrar start/end UTC, minutos humanos/agente medidos por administración y producción, espera CI separada, commits docs/código, guardias y CI funcionales (IDs), adquisiciones writer, correcciones, subcasos aceptados y evidencia, regresiones/errores. Si no medidos, null; no inventar. Comparar al cerrar P1/P2: guardias por paquete y por aceptación, proporción de commits administrativos, tiempo de ciclo, fallos escapados. Meta orientativa -30% a -50% de sobrecarga, no garantía; no comparar tamaños distintos sin contexto. Conservar test coverage y criterios adversariales. Si empeora seguridad/tiempo, revertir sólo método documental mediante CAS y guardia, sin borrar historia ni pruebas.

## B5 — Disposición
GO documental para piloto del método bajo gate sin modificarlo. NO-GO para código funcional nuevo hasta B7 G1A y nuevo READY válido. No ampliar rutas ni derechos, no cambiar scripts/guardia/CAS/CI existente, no activar SQL16 ACTIVE, PRE/POST, Apply, pagos, stock, V2 productiva, Auto/Noche; main/V4.4 intactos. No activar automatizaciones. La única excepción procedimental es agrupar unidades coherentes como paquete y consolidar documentación compatible, manteniendo todas las obligaciones del protocolo vigente. El permiso G1A se deja BLOCKED por B7 pendiente en lugar de READY obsoleto, conservando evidencia anterior y obligación final.

## B6/B7 — Reforma documental
No código ni pruebas funcionales nuevas. Revisar diff documental, HEAD, guardia de este commit y writer RELEASED; no declarar certificación del piloto hasta observar guardia real. Continuidad: cerrar G1A mediante artefactos originales y preparar P1 integral con método anterior intacto en sus requisitos de seguridad.
