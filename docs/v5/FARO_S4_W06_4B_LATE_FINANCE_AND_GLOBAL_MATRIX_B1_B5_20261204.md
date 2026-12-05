# W06-4B · Revocación Finance en el borde de COMMIT original (T05)
Base funcional d8fc76a65bfc084c199075a0aae564c849199470, 3B y 4A B7 PASS. No cambia código certificado sin evidencia; no amplía ninguna autoridad.

## B1
W06-3B verifica revocación tardía Household y expiración Finance después del receipt provisional. W06-4A ejecuta revocación Finance real por CAS tras APPROVED pero antes de APPLYING. El proceso competidor queda excluido mientras otro dueño conserva el lock. Falta ejercer una revocación local reentrante de la autoridad Finance mientras los dos efectos y el receipt todavía son reversibles: la custodia de la sesión del administrador Finance se comprueba para mutar policy pero no participa hoy del gate de negocio.

## B2
Reusar rol/custodia real de ambos owners, grant durable de Finance y el hook exacto pre-SQL-COMMIT del W06 original. Mantener V4.4 intacto y reutilizar su invariante de persistencia atómica. La sesión Finance sólo puede DENEGAR; policy durable, epoch, expiry y grant ligado siguen siendo necesarios. No reutilizar el Undo v17 ni construir dos Apply.

## B3
No alterar ACL mediante SQL de fixture ni confundir una revocación de otra JVM excluida con un cambio consumado. Usar revocación del holder Finance real con orden Household→Finance, una sola sesión root y monitor reentrante. Antes de iniciar, durante el binding y al final, exigir custodia viva adicional; inmediatamente antes de SQL COMMIT, combinar ambos roles y la policy durable del grant ya ligado. Peers cooperantes siguen serializados; no prometer una carrera asíncrona no demostrada.

## B4
Rutas exactas:
- v5/maintenance/src/main/kotlin/ar/com/faro/v5/maintenance/Sql16DevW06PinnedHost.kt
- v5/maintenance/src/test/kotlin/ar/com/faro/v5/maintenance/Sql16DevOwnerOperationPhaseBindingT2Test.kt
- v5/store/reality/src/main/kotlin/ar/com/faro/v5/store/reality/RealityW06Sql16AtomicAdmission.kt
- v5/store/reality/src/main/kotlin/ar/com/faro/v5/store/reality/RealityW06Sql16PinnedCore.kt
- v5/store/reality/src/main/kotlin/ar/com/faro/v5/store/reality/RealityStore.kt
- scripts/v5/faro-w06-matrix-evidence.py
- .github/workflows/faro-v5-w06-dev-final-finance-revoke.yml

Cablear un fence de sólo denegación desde el owner vivo de Finance al core y la autorización W06. Prueba dirigible revoca el holder Finance después de receipt provisional con House vigente; el hook debe alcanzarse, y tras reabrir no quedan compra, gasto, grant consumido ni recibo. La policy persistida no se borra silenciosamente por revocar la sesión y el Workspace queda en UNKNOWN si el intento ya se registró.

La misma CI, después de esas pruebas, agrega los otros casos validados contra sus ZIP/XML originales oficiales y HEAD exacto, usando sólo GitHub contents/actions read. Emitir por separado XML original del test físico y XML del auditor T01–T20; este último no reescribe los originales. Las dos pruebas locales provienen del mismo run y se validan en su paso anterior; B7 comprueba las dos descargas del run SUCCESS.

## B5
GO a dos pruebas originales: revocación en la ventana final, comprobando ambas filas y los receipts en SQLite; cuenta Finance ausente frena antes de registrar Review/attempt, como diferencial T18. Unir evidencia vigente de T05 temprano, expiración y exclusión con el caso tardío; no repetir B7 anteriores ni habilitar W07. El cierre global requiere los veinte casos verificados por sus originales y guardia final.
