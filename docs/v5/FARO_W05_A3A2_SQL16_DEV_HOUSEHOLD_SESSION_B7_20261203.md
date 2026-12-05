# W05-A3A2 · Sesión Household DEV ligada al owner original

## B7 — PASS 7/7, XML originales
Unidad `S4_W05_A3A2_SQL16_DEV_HOUSEHOLD_SESSION`. Entrada `bf75d9ba31114440a428aea83ca4a9b6696d1fe5`, guard 47180380946 SUCCESS. Preauditoría `b5c61bb850ffde315d3a372dd2f73226da9bccf4` guard 47212383785; READY exact4 `0f3352d15ce5f8e39cef2c1d41b421cfe399eccf` guard 47212558506, ambos SUCCESS.
B6 `8e53b6ce6840b2dd4866f35eea34b6b08a270665`, guard 47212912577 SUCCESS, CI 47212912747 6/7. La prueba interproceso detectó pérdida real de lock POSIX. RED_FIX `b2ccea35b8288291a2bff75d9ae9194ba3e46d69` guard 47213530186 SUCCESS y READY exact5 `f34319088dcfe343642225319629e025ba29f075` guard 47213721653 SUCCESS. La corrección `45f01f4bf3748ad1d9c55641d78e7a12fd4022ae` ya no abre el lock para medir sus bytes: usa tamaño cero, forma, inode y metadatos; el sello queda compatible. Reproducción aislada JVM/Python local: leer y cerrar otro descriptor liberaba el lock aunque Java seguía informando válido; la variante metadata-only mantuvo exclusión.

CI 47213938293 SUCCESS, job 144638321578; guard 47213938400 SUCCESS. Artefacto original 15778651658 enlazado al mismo SHA. ZIP SHA-256 `804b4efbf26a39d8d61996c7daa695c45bbbabc48c8a135a919d7e2b2f896513`; XML SHA-256 `33a55cbd3014529d5054a173cc208c02b0533df948f8d2b77d6cefc5bf4a5747`. Descarga y verificación independientes de los siete nombres y conteos: 7 tests, 0 fallos, 0 errores, 0 omitidos.

- `a3SessionReadsKitchenWhileSameRootLockExcludesOtherProcess` PASS
- `a3SessionRejectsCrossThreadEscapedAndStickyRevokedScopes` PASS
- `a3SessionDeniesWrongPinAndRevalidatesInodeBeforeReturningRows` PASS
- `a3SessionClosesNativePartialOpenBeforeOwnerReleases` PASS
- `a3SessionClosesAllInReverseAndQuarantinesWithoutMaskingPrimaryFailure` PASS
- `a3PinRejectsForeignExpectationAndRevokedOwner` PASS
- `a3FenceProcessDeathAfterFsyncNeverReopensRollback` PASS

La sesión verificó cinco SQLite de una copia DEV, proyectó Cocina SQL16 y mantuvo el mismo lock real frente a otro proceso desde el cutover, fence y pin hasta finalizar custodia. Cobertura de revocación irreversible durante el scope, ABA de inode, otro hilo, scope vencido, apertura parcial y orden de cierre; la inyección de cierre incierto verifica la política de cuarentena, no simula un fallo nativo real. Las cuatro bases no Reality tienen esquemas SQLite fixture; esto no certifica los cinco owners de producto ni Android. Imágenes originales intactas en la prueba interproceso. No se habilitó Apply, V2/SQL16 productivos, pagos, stock real ni Auto/Noche. No se probó APK ni Moto G15. A3A2 y W05 continúan abiertos.

### Próximo paquete funcional: primer recipe.save con recibo real
- Restaurar/verificar el mismo root, sello externo, digest de pin, `(generationId, sequence)`, operación y SWITCHED con fence durable antes de abrir Reality y Workspace en READWRITE/NOFOLLOW, sin CREATE/migración. Conservar los otros tres owners READ_ONLY y cierre inverso. La sesión actual no se convierte en autorización por booleano ni exporta ruta o conexión. El pin aislado no debe abrir por sí mismo un escritor.
- Reusar `HouseholdRecipe`, `HouseholdNeedQuantity` y el catálogo N-037. Plan con un sólo nodo `recipe.save` / Household / REALITY_MUTATION, serialización acotada y canónica, principal autenticado, generación, conversación Workspace seleccionada, revisión esperada e idempotencia. Versionar por par `(principal,recipe_ref)`; una fila borrada conserva su última revisión y no se admite como versión cero. No se introducen enlaces falsos a existencias.
- Aplicar revisión y confirmación humana en Workspace y tomar identidad comprobada otra vez tras pasar a APPLYING. Autoridad se chequea antes de PREPARED (hoy `RealityStore.resolveAttemptIdentity` escribe fuera de `run`), en la mutación y antes de COMMIT; no consultar Workspace bajo el mutex de Reality. Validar receipt/applied node antes de commit, ninguna emisión Outbox. El nuevo perfil sólo debe exportar las capacidades que necesita el ejecutor de receta.
- Insertar revisión SAVE y sus ingredientes en la misma transacción Reality que el `execution_receipt`, bajo FK diferida y revisión esperada verificada dentro de AtomicApply. Tras crash DEV entre COMMIT de Reality y el reflejo en Workspace, sólo reconciliar el recibo original; nunca reejecutar para curar un estado desconocido.
- Evidencia pendiente: fixture con Workspace V2 auténtico, revisión y aprobación separadas, create/edit idempotente, denegación sin aprobación/conversation mismatch/epoch y revisión stale, crash de JVM tras commit y antes de reconciliar, verificación de filas sin cambios en finanzas/inventario/outbox/copias fuente. A3A2 global sigue pendiente también de delete, menu plan/cancel y Undo según contrato.
- Estas notas diferenciales no otorgan READY ni B5 GO para escritura. Completar lista exacta separando el lifecycle DEV del API de dominio sólo si un límite de autoridad lo exige, sin repetir el cierre SQL16 ni la sesión de lectura.
