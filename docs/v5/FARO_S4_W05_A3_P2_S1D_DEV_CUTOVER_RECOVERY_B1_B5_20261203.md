# P2 S1D — cutover, reinicio y rollback acotados en copia DEV
Unidad S4_W05_A3_P2_S1D_DEV_CUTOVER_RECOVERY; base b9fd43fc94a8f0acd4c047be60a9e6a0fcc49f7a; guard 47154883310 SUCCESS. B7 de S1C docs/v5/FARO_S4_W05_A3_P2_S1C_BOOTSTRAP_ADMISSION_B7_20261203.md.
## B1 — hueco
S1B materializa cinco bases de cada generación con sidecars y sellos. S1C observa PRE y POST sólo sobre raíz, owner, operación y secuencias exactas. Falta una sola máquina de estados que publique y recupere SQL15→SQL16 en la raíz DEV, y que vuelva a SQL15 sólo cuando es seguro. Los writers históricos quedan fuera. No abrir hosts ni aceptar material writes.
## B2 — reutilización
Reusar FileDevRootLease/gate, Sql16DevExactPointerAppend, hash del bootstrap, política BootstrapTransitionPolicy y PRE/POST reales, no duplicarlos. V4.4 sólo referencia UX. Conservar bytes y sidecars genéricos, ticket, INTENT y journal anteriores.
## B3 — alternativas
Aplicar contrato oficial Java FileChannel.force y ATOMIC_MOVE ya revisados. ADAPTAR log append-only privado con temporal completo forzado, rename bajo único dueño del namespace y fuerza del directorio. El rename no es garantía no-replace sin esa exclusión; comprobar secuencia, inode temporal y destino ausente. DESCARTAR writes in-place, re-sellar o usar cuarentena como rollback. No prometer protección frente a escritores fuera del protocolo ni pérdida eléctrica absoluta.
## B4 — rutas exactas
- v5/maintenance/src/main/kotlin/ar/com/faro/v5/maintenance/FileSql16DevRootLeaseOwner.kt
- v5/maintenance/src/main/kotlin/ar/com/faro/v5/maintenance/Sql16DevBootstrapCutover.kt
- v5/maintenance/src/test/kotlin/ar/com/faro/v5/maintenance/Sql16DevOwnerOperationPhaseBindingT2Test.kt
- .github/workflows/faro-v5-p2-s1d-cutover-recovery-directed.yml
Secuencia única: VALIDATED→SWITCH_PREPARED→puntero N+1 SQL16→SWITCHED + POST. Recuperar desde journal preparado con SQL15 o N+1, bajo nuevo owner y verificando el sello con sólo adiciones exactas. Rollback explícito desde SWITCHED sin escrituras: POST previo→ROLLBACK_PREPARED→N+2 SQL15→ROLLED_BACK_POST_SWITCH→ROLLBACK_VERIFIED. Un reinicio puede terminar un rollback previamente durable, nunca decidirlo sólo por un error. Rechazar aceptación material, ABA/raíz ajena, fence/archivo extra o residuo desconocido. Copia únicamente, originales no mutados.
## B5 — GO acotado
Cinco pruebas nuevas: idempotencia y fuente intacta; proceso JVM realmente detenido con Runtime.halt después del puntero durable y recuperación bajo lease nuevo; interrupción tras preparar y durante rollback; no rollback si journal indica escrituras aceptadas; residuo desconocido o operación ajena sin mutación. Cuatro casos S1C afectados: nueve XML. La prueba de crash no cubre pérdida eléctrica ni el instante intermedio del hardlink con dos nombres: ahí se conserva el estado y se falla cerrado hasta reconciliación específica. Sin PRE/POST Android, Apply, producción, pagos, stock, Auto/Noche o G15; S1E no se da por PASS aquí.
