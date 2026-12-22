# FARO Cocina M4B2A — B7 PASS SCOPED DEV — 2026-12-22

## B7
CLOSED_SCOPED_DEV: conexión preparación, lotes MENU sintéticos y Undo exclusivamente por recibo, exact7 original más RED_FIX exact2 de test y workflow dentro de las mismas rutas autorizadas. Original ce9a5e7679e375684016abdc30bb85b95e3a0cc8; RED_FIX 39b4c44542433ec015999c6b4161fe84d88166ed; WAIT e893bc6eb13f2bba76bc2b4b2e275959bee5c55b. No cambios de producto en RED_FIX. No ampliación de autoridad, ni Finanzas, Inicio, diseño, datos reales, producción, G15, Auto/Noche.

Evidencia original CI 50952717939: 129 JVM PASS (24 mantenimiento, 4 generación, 101 superficie), Android b00 PASS (ausencia de asset), b01–03 a 100% PASS. Las tres fallas del observador p01–03 no cuentan como aprobadas; reemplazadas por ejecución nueva con oráculo corregido. CI aislada RED_FIX 50964739639 SUCCESS: productor JVM/APK SUCCESS, 100% p01–03 3/3, 200% b01–03 y p01–03 6/6. Lane negativa omitida intencionalmente en RED_FIX; se conserva evidencia original. Total único 129 JVM + 13 Android = 142/142 PASS, 29 PNG originales (1+8+6+14). XML sin fallas/errores/omisiones en casos acreditados, PNG válidos, API35, escala y preflight offline comprobados. Guardas READY 50964049390, código 50964739733 y WAIT 50964910912 SUCCESS.

### Evidencias inmutables
| Artefacto | SHA-256 ZIP | Alcance |
|---|---|---|
| 17502833723 | bbdfd73a639356fab025bae101cbb892eb0fda73be953bcb66f488ac2a2b4ba6 | original JVM |
| 17502409421 | 13ce61768e3320133fa4d36efee514f8a9276f1a5a919c6c3374b382bcff76d4 | b00 |
| 17502509363 | 52402df6bb19c32f0e192a1583fa40e237ea38d02bd65ad9945e1baccc82ffa4 | b01–03 100% original |
| 17507139301 | cb24d3f4f893d32f72ad9b0583be12f9f735a58612e8ddefa3be2197ab08d05e | productor RED_FIX |
| 17509495145 | 6d1155694110faa6201496b218f1fdbb54ac58eebd045a8998f9a3a3a3142525 | 100% RED_FIX |
| 17508367555 | bf6602d1c6f0f7480aec7e034e2f01c171644b97b7e5a7fe49c3b6afd6aa730f | 200% RED_FIX |
| 17508680865 | bfbc425453faeeb839af78a20c6245de0ee9c7104d6ddb68c77fcb12aa20a2c5 | APK sellado, metadata del ZIP |

APK app 0dfd87cebc24de6d7f31224d9656f0cf9ee1fb8edcf43d6abab7d58c29d14fbe; test 4e14f2f11ea2be0a957d518921870bc5568f563ede33045191bde000c17a3697. Hashes/tamaños locales, instalados y extraídos antes/después coincidentes en ambas escalas, source SHA igual. ZIP sellado grande no descargado independientemente; provenance verificada en evidencia local/dispositivo/pull. Home dirigida 50964739621 SUCCESS. S3 navegación 50952717385 intento 2 SUCCESS tras HTTP429, W05 A3C1 omitido por gating (no nuevo PASS).

### Límites y pendientes
No se acredita cierre M5/M6 global. No hay ensayo Android dedicado de muerte del proceso posterior a COMMIT; existe recuperación JVM por recibo tras fallo de acknowledgement/reacquisición, rotación Android antes de Confirm y regresiones W05 precommit. Tampoco se acredita caso dedicado del límite temporal de expiración ni matriz de foco por destino de preparación: filtro day>=today y revalidación de snapshot existen, deben verificarse integralmente en M5. Cuatro incidentes históricos OPEN antes de M5/M6: W02-E y W03-G Radar timeouts, A4 N015 XML antiguo, W05-A2D1B preflight antiguo NOT_RUN. No reabrir pruebas certificadas sin impacto. Siguiente: M4B2B medir/usar sobrantes, preauditoría READ_ONLY, autorización exacta nueva y READY; M4C abastecimiento, M5 integral, M6. Permiso BLOCKED, writer RELEASED tras CAS.
