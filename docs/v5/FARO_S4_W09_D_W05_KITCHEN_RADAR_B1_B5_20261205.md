# W09-D · Radar tipado de Cocina W05 en Inicio · B1–B5 exact5
Unidad S4_W09_D_W05_KITCHEN_RADAR_TYPED_DEV; base 73baf6d61ef38e3e22e791b0174257b2b6caf956. DEV aislado, no READY.

## B1 — Evidencia de fuentes
W09 A/B/C aceptados en su alcance; W05 A3 cerrado DEV. `FaroV5W05KitchenDevPanel` sólo lee después del gesto Abrir Cocina, con ticket interno que fija root/pointer/seal/pin/principal, sandbox DEV y SQL16 lease. `projectKitchenPlanning` entrega `KitchenPlanningPreview.Verified` (asOf, revision, menus, ingredientes/faltante por unidad) de SQLite autenticada. Stock SQL15 y proyección tipada Cocina SQL16 son distintos; no sustituir uno por otro ni parsear textos visuales. Test `kitchenReadsRealSql16ReceiptsAtFont200AndRevokesOnPause` ya usa arroz y planes/receipts auténticos en copia DEV.

## B2 — Reutilización
Adaptar W09-A y superficie Inicio ya montada; aplicar la idea L09/L10 V4.4 de evidencia y certeza, no nueva raíz ni puntuación, no agregar a Chat de otro dueño. Reutilizar mismos controles de root W05 y `withPinnedKitchenPlanningReadDevOnly`, sin ampliar ticket ni abrir una segunda sesión al navegar. No repetir operación de Cocina ni mutar S4 real.

## B3 — Alternativas
USAR lectura fresca del forecast tipado por el mismo reducer W05, desde el ticket y consentimiento de Cocina existentes. ADAPTAR Android `FileObserver` (https://developer.android.com/reference/android/os/FileObserver) sólo como señal conservadora de revocación del directorio active canónico y sólo mientras la consulta vive, nunca como fuente de auth ni analizador de rutas aportadas por usuario. Mantener prueba de pointer/pin/ACL al leer y fail closed si no puede validarse. Reusar CTI Android/KVM/fixture de workflow W05 certificado con filtro exacto. DESCARTAR leer state textual/cache, extender CAS/privilegios, autoabrir fuentes o sostener lease exclusivo durante render.

## B4 — Rutas exactas
- `v5/app/src/v2CoreDev/kotlin/ar/com/faro/v5/app/FaroV5V2CoreDevActivity.kt`
- `v5/app/src/v2CoreDev/kotlin/ar/com/faro/v5/app/FaroV5W05KitchenDevPanel.kt`
- `v5/app/src/v2CoreDev/kotlin/ar/com/faro/v5/app/FaroV5W05KitchenRadarRead.kt`
- `v5/app/src/w05AndroidTest/kotlin/ar/com/faro/v5/app/S4W05KitchenAccessibilityAndroidTest.kt`
- `.github/workflows/faro-v5-w09-d-kitchen-radar-android.yml`
En el mismo shell W05, sólo después de Abrir Cocina y ticket vigente, usar consulta efímera Inicio. Instalar invalidación local de close/ticket y watcher mutacional en ruta de records active verificada NOFOLLOW; no mantener lease al pintar. Lectura autenticada y pointer exactos al construir preview, repetir validación tras lectura antes de aceptar. Mostrar únicamente missing positivos y acotados por item/unidad, 7 días, CONDICIONAL, fecha asOf, ledger revision y falta de otras fuentes. Ningún stock/pago/compra cambia; si no hay ticket, raíz no canónica, watcher no disponible detectable o lectura incompleta: unavailable, no crear raíz. API35 con fixture original sellado y caso dirigido extendido a Inicio, fuente 200%, señal estimada y revocación; conservar equivalencia de datos/recibos.

## B5 — Adversarial y STOP
Lectura denegada antes del gesto Cocina, cambio de ticket o pin mientras lee, root alias/no real, cancelación y pause, no interpretar missing como consumo aplicado ni mezclar unidades, sin permisos OS nuevos. Verificar ZIP/XML originales exact SHA, escritura SQL16/stock/pagos/producción OFF, H4 y otras ramas intactas. GO limitado a esta lectura **sólo si** la implementación satisface invalidación estricta y verificación real de pin; si no se puede, mantener NO-GO y no abrir B6 sin evidencia. W09 global no cerrado; W10/W11 siguen pendientes.
