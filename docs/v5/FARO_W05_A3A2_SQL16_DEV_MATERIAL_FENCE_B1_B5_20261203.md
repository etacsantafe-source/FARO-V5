# W05-A3A2 · Barrera de rollback SQL16 DEV aislado
Unidad `S4_W05_A3A2_SQL16_DEV_MATERIAL_FENCE`. Base `0dd0d93b5d4372c3b0ef748528d02dcd8b8b93e8`, guardia 47168614007 SUCCESS. Este contrato no habilita CRUD, Android ni producción.

## B1 — Evidencia
P2 ya certificó la copia privada sellada y la selección SQL16 sin escrituras (21/21 + 4/4); no repetir certificación. `Sql16DevBootstrapCutover.readState` rechaza cualquier journal con materialWritesAccepted=true y verifica todo el árbol. `FileSql16DevRootLeaseOwner.requireBootstrapAdmission` POST vincula puntero completo, lease, ticket/INTENT y ausencia de replay ajeno con el digest externo del materializador. `BootstrapLifecycle.kt` impide reactivar SQL15 cuando el bit monotónico está armado; `FileBootstrapJournal` usa una transición canónica de misma fase pero no puede publicar en la raíz aislada. Falta demostrar la publicación segura del bit antes de cualquier futuro writer; hoy el rechazo de rollback se prueba con un registro inyectado, no publicado por esta autoridad.

## B2 — Reutilización
Reutilizar raíz privada, lease revocable, gate, evidencia POST, identidad del puntero y journal versionado de P2. Sin cambios en P2 certificado, formato, SQL, dependencias ni V4.4. Usar AtomicApply y recibos de negocio sólo en un paquete posterior con un grafo real; no confundir reserva de rollback con un recibo o un grant.

## B3 — Decisión
Añadir un paso explícito que reserva irreversiblemente la barrera bajo lease cooperativo antes de exponer cualquier writer. Publicar exactamente un registro de fase SWITCHED con materialWritesAccepted=true usando el mismo append/fsync de journal de la raíz privada. No afirmar HEALTH_VERIFIED, COMPLETED, escritura SQLite ni salud del host. Rechazar marker paralelo, flag de memoria, fake COMPLETED y exclusión de archivos del sello. La reserva sacrifica rollback incluso si aún no hubo una escritura; es deliberadamente conservadora y sólo opera en copia privada DEV.

## B4 — Contrato exacto
- Sólo operación original SWITCHED, puntero esperado completo e identidad observada, lease vigente, POST original probado, sello externo íntegro. Sin switch implícito, recuperación lateral, chmod, ALTER ni acceso a producción.
- Devuelve únicamente la identidad del puntero/reserva, no un token de escritura ni una conexión. La misma llamada con el mismo sello tras reinicio valida exactamente el registro extra N+1 y todo el historial original; no escribe de nuevo. El modo P2 existente continúa rechazando un journal armado e impide rollback. Una fase distinta, puntero ajeno/ABA, raíz incorrecta, journal duplicado/temp desconocido o corrupción no admite ni limpia.
- B6 exact4, no se autorizan más rutas:
- `v5/maintenance/src/main/kotlin/ar/com/faro/v5/maintenance/Sql16DevBootstrapCutover.kt`
- `v5/maintenance/src/main/kotlin/ar/com/faro/v5/maintenance/FileSql16DevRootLeaseOwner.kt`
- `v5/maintenance/src/test/kotlin/ar/com/faro/v5/maintenance/Sql16DevOwnerOperationPhaseBindingT2Test.kt`
- `.github/workflows/faro-v5-w05-a3a2-material-fence.yml`
- Que no haya grant material aún es un punto de aceptación; apertura WAL de cinco almacenes con contrato separado, escritura COMMITTED con recibo y recuperación quedan pendientes. No relajar verificación exacta para dar por resuelto el grafo posterior.

## B5 — Dictamen y pruebas
GO acotado a la reserva durable en Linux/JDK21 DEV aislado. Negativas: PRE y puntero esperado con ABA, operación ajena, revocación; no cambiar originales. Probar con JVM hija que se detiene antes de publicar (rollback aún permitido) y después del fsync de publicación (nueva instancia verifica reserva; rollback prohibido). Caso directo: un solo registro extra, SQLite y WAL/SHM copiados intactos, idempotencia, sello ajeno y rollback rechazado. Regresión dirigida de P2 cutover y admisión PRE/POST. No tolerar residuos no autenticados; no afirmar tolerancia a pérdida eléctrica arbitraria ni a escritores no cooperativos.
A3A2 CRUD sigue NO-GO hasta apertura real, primer recibo de negocio y B7 en sus alcances. SQL16/V2 productivos, Apply automático, pagos, stock real y Auto/Noche OFF.
