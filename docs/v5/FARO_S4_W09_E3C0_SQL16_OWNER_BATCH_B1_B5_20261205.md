# W09 E3C0 · Lote read-only Finance + SmartCompra SQL16 bajo una raíz DEV
Unidad S4_W09_E3C0_SQL16_OWNER_BATCH_READ_DEV. Preauditoría diferencial, no READY. Base 277ff60b2d5b570480d2b3c1256fe1c4ae43aee1: E3B CI 47498387754 original 15923293754 B7 en su alcance; E3A lector Finance WAL y denegación 47497464760 original 15923416378. Esta unidad no agrega issuer de Android ni certifica W09 GLOBAL.

## B1
La misma raíz SQL16 implementa los dos lectores, pero no se probó una ruta que combine sus resultados con permisos independientes en una misma custodia sin transferir datos. `FileSql16DevRootLeaseOwner` y sus dos lectores ya aplican full pin, identidad real, read-only, referencias revocables y lease. Ambos lectores viven en maintenance; ninguna Activity debe poder llamarlos con Boolean fabricado.

## B2
Reusar observadores y constructor validado, no duplicar aritmética Finance ni decoder Evidence. Una sola raíz/owner y el mismo gate de quiescencia; el lote no emite/acepta garantías de escritura ni fuerza nueva conexión por owner fuera del scope certificado. Usar scopes sólo exactos, no abrir fuente si es ausente/denegada. Sin owner nuevo ni POST al Chat. Se conservan W02/W03/W05; no adscribir fixtures de otra app como resultado.

## B3
AOSP app sandbox https://source.android.com/docs/security/app-sandbox y SQLite WAL https://sqlite.org/wal.html. Opción preferida: ambas observaciones bajo una instancia ya seleccionada en el mismo UID de DEV, con autorización por separado. No utilizar IPC ni copiar datos, no remitir el scope Kitchen como general ni utilizar transacciones cross-db. Una denegación previa aislada marca esa fuente ausente; un error de integridad/custodia debe impedir el lote y no transformarse en «sin novedades». Un latch global que otorgue lectura a todos con un click queda descartado. Conservar límite de app sin red.

## B4 — Rutas exactas
- v5/maintenance/src/main/kotlin/ar/com/faro/v5/maintenance/FileSql16DevRootLeaseOwner.kt
- v5/maintenance/src/test/kotlin/ar/com/faro/v5/maintenance/Sql16DevOwnerOperationPhaseBindingT2Test.kt
- .github/workflows/faro-v5-w09-e3c0-sql16-owner-batch-read.yml

Composición interna: snapshot escalar del puntero real antes y después, en el mismo OS lease/MaterialWriteGate que los ports SQL16. El intento incluye opciones Finance (ticket + Request exacto) y comercio (Need + Evidence2 tickets); verifyCurrent independientes y revalidar antes de devolver. Sin scope o pin incompatible => esa fuente no disponible; si el root real se invalida, descartar todo. No guardar dato, no derivar adquisición de otro scope, no postear ni sumar monedas. Los dos lectores se ejecutan sin solapar conexiones; no se promete una sola transacción entre owners. Pruebas: mismo fixture SQL16 con Finance y dos SKU; ambos datos verdaderos cuando ambos scopes existen; ausencia/revocación de cada dominio no devuelve parte ajena, conserva la fuente aún autorizada; no llamar callback de la fuente omitida. Correr regresiones E3A/B afectadas en el mismo workflow (2 + 2 casos) y validar XML original. Guardar checkpoint con pruebas reales, no declarar Home/Chat o W09.

## B5
GO backend sólo después de guardia y READY exact3. El gate y lease no emiten permisos de los owners, el lote no convierte una falla de integridad en información. Si el diseño pide introducir un issuer Android, shell, raíz nueva o transferencia, STOP para ese cambio hasta auditoría propia. E3C0 no autoriza W10/W11, H4 ni efectos productivos.
