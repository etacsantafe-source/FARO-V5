# A3C1 · Preflight real API35 para montar Cocina SQL16 DEV
Unidad S4_W05_A3_A3C1_SQL16_DEV_API35_PLATFORM_PREFLIGHT, no READY. Requiere B7 A3C0. A3C1 queda abierto hasta UI conectada y accesibilidad.

## B1 — Evidencia
A3A2–A3C0 probaron backend Kitchen sólo en Linux/JDK21. A2D1B y FaroV5CoreDevRootLeaseApi35Test probaron SQLite/root leases y fuente 200% en el DEV aislado de stock SQL15, no el lector de directorio seguro/de identidad que exige este pin SQL16. No reutilizar los inodos de un pin Linux en otro filesystem. Existing SmartCompra ofrece puente de lectura, no Kitchen activo.

## B2 — Reutilización
Contrato A3C1 de 2026-11-28, comparación P03 V4.4→V5 y emulador aislado v2CoreDev. Reusar Activity, escala 200%, KVM, AppId y chequeo de permisos de stock en la campaña posterior. No importar V4.4 ni instalar en el Moto.

## B3 — Alternativas
Descartar declarar emulador por inferencia JVM y fallback inseguro sólo por Path. Probar las primitivas reales del mismo sandbox API35: SecureDirectoryStream encadenado y NOFOLLOW, atributos unix identidad/link count, directorio fsync, publicación atómica y SQLite existente WAL-aware/no CREATE. Un NO-GO del provider preserva el backend Linux y exige adaptación distinta antes de montar escritor Android.

## B4 — Rutas exactas (sólo test/CI)
- v5/app/src/w05AndroidTest/kotlin/ar/com/faro/v5/app/S4W05KitchenSql16PlatformApi35Test.kt
- .github/workflows/faro-v5-s4-w05-a3c1-sql16-api35-preflight.yml
Qué cuenta: XML original de dos pruebas de plataforma y APK sólo fixture DEV, no aceptación de UI, integridad de cinco storages de negocio ni prueba física. Mantener V2/SQL16 productivos/stock real/pagos/Auto/Noche OFF. No tocar launcher.

## B5 — GO de probe, no de app
SDK API35, app ID aislado sin Internet, raíz temporal propia, symlink denegado y hardlink detectado, fsync/rename corroborados, SQLite existente versión 16 fixture con lectura WAL-aware y rechazo si falta archivo. No rebajar identidad o canal si falla. Luego reauditar wiring auténtico y UI con fuente 200%, no reportar A3C1 terminado por este probe.
