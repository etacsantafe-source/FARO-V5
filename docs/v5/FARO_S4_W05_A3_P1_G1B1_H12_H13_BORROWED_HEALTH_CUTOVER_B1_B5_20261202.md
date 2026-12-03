# FARO V5 · G1B1 · H12/H13 cutovers DEV con grafo prestado para health
Unidad `S4_W05_A3_P1_G1B1_H12_H13_BORROWED_HEALTH_CUTOVER_SHARED_LEASE`, base funcional `59c8c03a34085d870fd2c15fb6ef1535d75018bd`; sólo tras B7 H14/H15 cutovers.
## B1 — delta
H12/H13 aún usan canal crudo de root e inspección prestada a través de `openActiveHousehold12/13ForHeldDevHost`. Health target usa `.use` y cierre legado del grafo, a diferencia del verificador WAL READONLY de H14/H15. Abrir target monta cinco stores; close legado puede absorber cierre incierto. El coordinador preserva StoreCloseUnverified directo pero no un cierre suprimido por otra falla.
## B2 — reuso
Reusar FaroV5DevCutoverLeaseFence previamente verificado en cutovers H14/H15 y `closeVerifiedDev()` de cinco owners, sin duplicar lease dentro del helper prestado. V4.4 no define el equivalente durable.
## B3 — alcance técnico
Cambiar los owners H12 y H13 al mismo contrato de raíz, callbacks, y bordes en pointer/journal/replay-fence. Añadir opt-in interno a open prestado para cleanup verificado si health/open falla antes de devolver grafo. El default de lectores previamente certificados y los writers existentes no cambia. Agregar helper `useVerifiedGraph` sólo para estos préstamos: cierre comprobado antes de devolver health, mantiene la falla primaria y la causa suprimida, la tipa y retiene raíz antes de que coordinación vea health false o rollback. No abrir otro grafo mientras haya incertidumbre. No alterar formatos, fases, tickets, flags writable o sensores de Android.
## B4 — exact7 y aceptación
- `v5/store/generation/src/main/kotlin/ar/com/faro/v5/generation/FaroV5Household12Evidence2DevJournaledCutover.kt`
- `v5/store/generation/src/main/kotlin/ar/com/faro/v5/generation/FaroV5Household13Evidence2DevJournaledCutover.kt`
- `v5/store/generation/src/main/kotlin/ar/com/faro/v5/generation/FaroV5DevCutoverLeaseFence.kt`
- `v5/store/generation/src/main/kotlin/ar/com/faro/v5/generation/FaroV5GenerationStoreGraph.kt`
- `v5/store/generation/src/test/kotlin/ar/com/faro/v5/generation/FaroV5Household12Evidence2DevJournaledCutoverTest.kt`
- `v5/store/generation/src/test/kotlin/ar/com/faro/v5/generation/FaroV5Household13Evidence2DevJournaledCutoverTest.kt`
- `.github/workflows/faro-v5-s4-w05-a3-p1-g1b1-h12-h13-cutover-lease.yml`
Java21 dirigidas H12 9 (8+1), H13 11 (10+1), total 20. Nuevas: fallo tipado suprimido con grafo H12 abierto, sense de rollback bloqueado y lease retenido; H13 cambio de identidad en SWITCH_PREPARED bloquea CAS, replay y writes. Cero fallos/errores/skips XML original. No extrapolar falla nativa sintética a native fault injection física, ni a procesos que no cooperan.
## B5 — GO condicional
Sólo los dos cutovers DEV prestados, después de guardia y READY exacto. Preservar H10/H11, selector, API35, G2–G5 y todas las negativas. No activar SQL16 ACTIVE, V2 productiva, pagos, stock real, Apply adicional ni Auto/Noche.
