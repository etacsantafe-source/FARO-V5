# SmartCompra M3 propuesta B — B7 visual DEV
2026-12-23 ART. Unidad S4_PRODUCT_FIRST_SMARTCOMPRA_M3_B_VISUAL_DEV.
## B7 — PASS acotado
Fuente 24bd857fb04e262e9758e43bd983a65b4f09bf6c (tree 7945931732b776bf5f10e34c8f8840ba03749b19), READY 375f1606ccd7fcf8db433cdd9e551666c223ba7e guard 51231152771 SUCCESS; guard fuente 51232126346 SUCCESS, WAIT_CI 3290c549660725054daa95fad36ac68f62c8d5ca guard 51232268324 SUCCESS.
CI [51232126555](https://github.com/etacsantafe-source/FARO-V5/actions/runs/51232126555), intento 2, cuatro jobs SUCCESS. Intento 1 detenido antes de compilar por Maven HTTP 429, artefacto rojo preservado 17621001572; recuperación focalizada del mismo SHA sin cambiar código. No confundir otras CI históricas no aplicables.
Originales descargados: ZIP SHA256 y CRC verificados, manifest del productor y bytes de APK app/test del tar verificados; 28 comprobaciones de procedencia (app/test antes/después por siete fases, expected/local/device/pull) coincidentes. Paquete ar.com.faro.alpha.productfirstdev; sin INTERNET en permisos; API35, avión 1/wifi 0; preflight PASS.
- APK app SHA256 44fd9962e2252fbf374cccb0c84d31cc03d276f7c65ffd0a3edc9a08874523ef
- APK test SHA256 b9f56a67459662664355782bda3a10c339f788ecb0ab1ffcd0cd3ee4945f4077
- 7 XML originales: un testcase por XML, cero failures/errors/skipped y exit 0. s01 (host ordinario sin fuente y navegación), s02 (preview explícito, tabs, filtros y detalles), s03 (parcial fail-closed) en 100% y 200%; h01 (handoff contextual Cocina, gesto nuevo y revocación) 100%.
| Escala/caso | SHA256 XML original |
|---|---|
|100 s01|746f2d63eabda5a5abc5b599024c397aa55ac901bfd78167203c94ff0c0177fc|
|100 s02|33629ddb789c3599954b7d6d35f1029c6f1afab18d3211609313218c1108d4ce|
|100 s03|55d12ca4d3df28052f0572222c86bd18348493ff0a86a3d7ec07e1eb3cb3f72c|
|200 s01|131150478dc572e90e8d673aba32e3cc328eba191aad3da3c05100a571da67ce|
|200 s02|06706dcdbcdf1a194783b38408ab675fc519ca24523802c421eacfe3f56c8a45|
|200 s03|bf3a395f520e3c020b0159491982590c1d33fe28bd507daa0ec56468e5ffb47b|
|100 h01|9859151c8369f5a51afad58d76e9af2d88481ff8e607d1f91af5da5789c4420b|

Artefactos originales (mismo source y run):
- 17622865124 faro-smartcompra-m3-connected-handoff-originals-1.0-2: sha256:163d537c0b722edd2970e912259395708c90e2fc292e7af348ac7dc87ef9496e
- 17622080749 faro-smartcompra-m3-positive-51232126555-2-24bd857fb04e262e9758e43bd983a65b4f09bf6c: sha256:aae6e457c996d1ffbe2cd5292853b596a8bbb63d3e427c05a931c189497cb14d
- 17622001614 faro-smartcompra-m3-connected-visual-originals-2.0-2: sha256:d304799e2b9a80688ae624dae5fe11af3fb02147b68672bcc7cb5da4440c8123
- 17621493695 faro-smartcompra-m3-build-originals-2: sha256:ffd05370a20c1cc284e7e48f6f87894c97628557b491be9d4f48424eb7f66f66
- 17621001572 faro-smartcompra-m3-build-originals-1: sha256:0e14aec776a3616cf3c00a74eddcfa12a7af226dc2d423aea7df3e427f5b30cb
- 17620724011 faro-smartcompra-m3-connected-visual-originals-1.0-2: sha256:ba2cb4d4f7cc1c9b7231eae30743b8f6f73d262ad529466cc8ea52fd5c9fdde1
24 PNG originales distintos verificados y capturas al 100% revisadas visualmente: portada con cantidad/estimación parcial, tres tabs, lista, barras de precios, inventario y filtros, claro/oscuro. Diseño B materializado con primitivas FARO, no pixel exacto; ajuste fino y aceptación visual humana pendientes. Fixture rotulado sintético, no fuente auténtica. Host ordinario no inventa importes/stock; no Review/Apply nuevos. M3 certificado sólo alcance visual, no M4/M5/M6. h01 regresión contextual PASS. G15 NOT_RUN. Sin cambio de motores W05/W06/W07, Inicio, Finanzas, Cocina, producción, pagos, Auto/Noche.
Siguiente: M4 diferencial READ_ONLY y alcance exacto: lecturas autorizadas de SQL16 de Household, contexto Cocina y cobertura; Review/Apply/recibos/Undo sólo tras verificar compatibilidad y admisión reales de contratos existentes. Comparación exige precios con procedencia, moneda, vigencia y misma canasta, sin inventar cotizaciones ni habilitar escritura. No nuevo permiso funcional; BLOCKED, writer release esperado 4585 y guardia de publicación por verificar.
