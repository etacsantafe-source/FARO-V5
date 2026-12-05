# FARO V5 · G1B1 · revocar antes de soltar el root Core DEV
## B1 — Hallazgo
Session.close marca alive=false, pero revoca préstamos, bindings, listeners y dispatcher antes de entrar al catch que protege graph.closeVerifiedDev. Un revocador que lance aborta cleanup, deja alive=false y omite retención fuerte en cuarentena; el retry queda sin efecto. openSession también puede dejar una lectura ya creada viva si rollback de suscripciones arroja antes de revocarla. El abrir puertos de asistente no está serializado con close. El ready publicado sí observa alive y admission, conservarlo.
## B2 — Contratos existentes
Mantener material gate, root propio Core o Finance9 prestado, FileDevRootLease.quarantineAfterUnverifiedClose, StoreCloseUnverified y cierre verificado de cinco owners. Sin otro canal, thread o servicio. V4.4 no tiene este lease. No cambiar cierres de shipping ni dispatch remoto.
## B3 — Semántica
Invalidar admission sin liberar el recurso externo al comienzo del close, revocar consumidores antes de cerrar stores y conservar primary/suppressed de tareas independientes. Si alguna revocación falla, no afirmar que puede desmontar grafo o liberar root: retener el mismo grafo/lease en cuarentena, prohibir nueva admisión y no reintentar implícitamente. Antes de cerrar el grafo fallido de openSession, apagar su alive y limpiar cada suscripción; incertidumbre de revocación se tipa y sube al catch dueño. Serializar openAssistantPorts con la sesión para que no nazca un dispatcher después del cierre. No esperar tareas con el gate tomado ni cambiar orden de la liberación cuando todo cierra correctamente.
## B4 — Scope exact3
Unidad `S4_W05_A3_P1_G1B1_CORE_DEV_REVOCATION_BEFORE_CLOSE`:
- `v5/app/src/v2CoreDev/kotlin/ar/com/faro/v5/app/FaroV5V2CoreDevAuthority.kt`
- `v5/app/src/testV2CoreDev/kotlin/ar/com/faro/v5/app/FaroV5V2CoreDevRootLeaseTest.kt`
- `.github/workflows/faro-v5-p1-g1b1-core-dev-revocation-close.yml`
Suite Core DEV root lease con originales JVM: 13 regresiones (incluido proceso competidor) y dos nuevos casos. Inyectar excepción de revocación verificando admission false, pin igual, root retenido y ninguna liberación externa/reapertura; comprobar que el cleanup múltiple conserva la primera excepción y sigue intentando revocaciones independientes. Sólo la primera es una prueba del owner real; no afirmar nueva prueba API35 ni falla nativa.
## B5 — GO condicional
Tras B7 archive, guard documental, exact3 READY y preflight. Si un revocador requiere esperar con el gate tomado u otra autoridad, STOP y rediseñar. Esta unidad sola no cierra G1B/G2+. SQL16 ACTIVE, V2 productiva, Apply, pagos, stock real y Auto/Noche OFF. main/V4.4 intactas.
