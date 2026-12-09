# Producto Primero · P0-04C1 · raíz sintética autenticada para el presupuesto DEV

Base exacta `0643906673129cb6361993e70d0caf8a8916d6a1`, guardia 48411956372 SUCCESS. Unidad propuesta `S4_PRODUCT_FIRST_F2_P004C1_FINANCE_WRITE_ENROLLMENT_DEV`. B1–B5 diferencial; DOC_ONLY, NO READY, B6/B7 NOT_RUN. P0-04C y su Apply quedan abiertos.

## B1
P0-04B B7 (CI 48410050115, 3 originales) prueba Review del Chat activo con envelope no ejecutable. No se promociona ese envelope. W10P1 (CI 47566634090, 3 XML) prueba presupuesto y recibo reales DEV con Review alojada en el Workspace de SU root SQL16. En ProductFirst el Workspace visible es distinto y es canónico; FileSql16DevRootLeaseOwner limita el host de presupuesto a la identidad exacta W10, y Sql16DevFinanceBudgetHost abre también Workspace allí. No es un adaptador ProductFirst. El lector P0-03B viene con su propio archivo confiable, root de lectura, key y pin: no ampliarlo ni copiar datos desde él.

## B2
Reusar el camino sellado de Sql16DevSyntheticEnrollment.enrollFresh y verify, el author offline Gradle usado por P0-03A y el transporte Android no-replace que ya verifica paquete, UID y V2 OFF. Reutilizar criptografía, validación ZIP, lock y fsync de FaroV5ProductFinanceSyntheticRead con dos perfiles cerrados; la consulta existente seguirá fijada al perfil de lectura sin selector del caller. V4.4 no ofrece una identidad transferible para este DEV: no importar almacenamiento ni credenciales. El presupuesto y la autoridad de ejecución W10 quedan intactos.

## B3
ADAPTAR [Android Keystore](https://developer.android.com/privacy-and-security/keystore): clave no exportable de instalación, alias y dominio HMAC propios; no es consentimiento de Finance. RECHAZAR una carpeta extraída/escaneada como fuente confiable. [SQLite Backup API](https://www.sqlite.org/backup.html) permite snapshots consistentes, pero copiar un root existente no prueba identidad/alcance ni autoriza llevar datos; aquí fabricar una imagen desde fixtures sintéticos. [SQLite WAL y ATTACH](https://www.sqlite.org/wal.html) no garantizan COMMIT en conjunto entre bases WAL tras caída: el diseño C2 debe preservar una sola transacción material de Reality más reconocimiento posterior exacto.

## B4
Crear perfil técnico separado: `faro-p2-sql16-productfirst-finance-write-v1`, operación `p004c1-product-finance-write-original`, generación `p004c1-product-finance-write-sql16` y puntero completo de la imagen build-authored (secuencia fija verificable). Asset, propósito, dominio HMAC, alias, lock, testigo y generación diferentes de P0-03 y W10. Preparar cinco stores vacíos o sintéticos, presupuesto no aplicado; ninguna conversación de ese paquete equivale al Chat visible. En Android, ingreso explícito de prueba para la nueva imagen, no desde abrir Inicio/Chat ni consulta de saldo, sin nueva pantalla y sin vínculo a Apply. La entrada DEV devuelve sólo verificación/sí-no, nunca handle de base, lector general, pin reutilizable ni grant. Ante root extraño, alias ausente, archivos cambiados o instalación parcial, denegar sin resellar, borrar, sustituir o recuperar por heurística. La escritura de aprovisionamiento es exclusivamente técnica sobre la copia nueva; no se escribe negocio.
Rutas exactas propuestas (7):
1. `v5/app/src/productFirstDev/kotlin/ar/com/faro/v5/app/FaroV5ProductFinanceSyntheticRead.kt`
2. `v5/app/src/productFirstDev/kotlin/ar/com/faro/v5/app/FaroV5ProductFinanceWriteEnrollment.kt`
3. `v5/maintenance/src/main/kotlin/ar/com/faro/v5/maintenance/Sql16DevSyntheticEnrollment.kt`
4. `v5/maintenance/src/test/kotlin/ar/com/faro/v5/maintenance/Sql16DevOwnerOperationPhaseBindingT2Test.kt`
5. `v5/maintenance/build.gradle.kts`
6. `v5/app/src/productFirstG0AndroidTest/kotlin/ar/com/faro/v5/app/S4P004C1FinanceWriteEnrollmentAndroidTest.kt`
7. `.github/workflows/faro-v5-product-first-p004c1-finance-write-enrollment-android.yml`

## B5
Pruebas: Linux valida imagen nueva, identidad/operación/secuencia y cinco stores, sin fila de presupuesto ni recibo. Android API35 verifica ausencia antes del gesto de prueba, instalación idempotente, revocación, relectura no reemisora, cruce inválido de testigo y rechazo ante bytes o identidad incorrectos; conserva archivo y raíz P0-03 certificados y sin capacidad Apply. El APK de prueba identifica paquete único sin INTERNET; XML originales por SHA. No certificar un root preparado como capacidad de escritura de Finance.

## Encadenamiento C2 (READ_ONLY)
Preparar una Review ejecutable nueva en Workspace canónico; tomar una autoridad Finance por intención exacta, enlazar raíz SQL16 y Workspace sin clonar Chats, revalidar sesión/owner/generación/revisión/fingerprint al COMMIT. En Reality, presupuesto no monetario, intento COMMITTED y recibo de ese mismo tx en una transacción. Si cae después del COMMIT y antes de reconocerlo en Workspace, comprobar intento y recibo exactos; jamás resubmit, inferir por último recibo o declarar rollback. Si no hay prueba suficiente, UNKNOWN. Requiere scope y permiso propios. Sin pagos, stock, W11, G15, producción, Auto/Noche ni Work/Codex.
