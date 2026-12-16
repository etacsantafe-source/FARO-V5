# FARO V5 — cierre de recuperación de regresión histórica
16/12/2026. Unidad FARO_HISTORICAL_REGRESSION_GATE_ALIGNMENT_V1. Exact19 source 7d5961f51d845222973ddf7034c311ecc8673646, RED_FIX exact10 source 2cc24b01826be06b3b4ed44f8d147aa79ddf1a37, READY d0d286c3727bee17bab8468a2f13a71c3f664bc7 y guard 49796836130 SUCCESS.
## B7
PASS dirigido del paquete. Los 11 workflows del RED_FIX exact10 (10 regresiones + guard 49797346595) finalizaron SUCCESS. Se conservan nueve regresiones SUCCESS de exact19 en su SHA original, guard 49794286542 y paquete W01 exact3 23/23 certificado con guardia de cierre 49792223282. Los 19 controles de autorización ya estaban verdes. No se atribuye al SHA final una ejecución nueva de los nueve workflows conservados. No se repitió M4B ni su campaña Android.
Verificación independiente en contenedor: diez ZIP descargados del SHA RED_FIX, SHA256 coinciden con digest publicado, CRC OK, 30 XML, 258 ejecuciones PASS, 176 casos distintos por clase/nombre de 21 clases. Cada inventario coincide exactamente con los originales del SHA exact19, cero omisiones, duplicados, failure/error/skipped; no se reconstruyen XML. Preauditoría de inventarios fuente en FARO_HISTORICAL_REGRESSION_XML_RED_FIX_EXACT10_20261216.md.
Run | artifact | SHA256 ZIP | casos
49797346687 | 16997369620 | a49c21be1e97e83f88bbfd473d3ae83d94d3e9c46e505bcf0ef2640914f789a5 | 20
49797346672 | 17000196120 | 12c7538766a7d3a5aea8caa755f46308e7b4defec0236d4e071fd8d691918239 | 11
49797346699 | 16999930716 | c826e34e6978221b0f09ba5a6958fa475f630e7eaa4055f9abb62c1bf8921acd | 15
49797346775 | 16997814202 | f4114bf54d65ed6c37b26451899e11804af22337e714e48450e89ef1c9cd51ba | 28
49797346701 | 17000695102 | c4437f71c681369cd4612f0dadabeb92545d14cafd127c1372596a88e065019a | 39
49797346663 | 16998689344 | ae246148c80c3ab000e73676683d37eb09a33994ff447f693cffb975d77ca302 | 34
49797346784 | 16999771118 | 790f4ac0880c26f2023097733ef1b6926cc1070d43a11acca63cad684d9645bd | 29
49797346765 | 16998689947 | 2e35d7c8160db26e073485ae0f49ca35b0450b4a65119fab81d2d39563dfb8ff | 20
49797346611 | 16999400934 | b0b6916fefbff8983f447e69d8e6fe7023ba838c5b74352d21c91350592311b1 | 48
49797346798 | 16996764975 | 280ec4082bb0259df9fdfea100f7176eb918d49c5a38471f593b8e20561fc09e | 14
A2E0 job 153420151007: compilación, XML y verificación DEV APK (package, launcher y permisos prohibidos según workflow) SUCCESS, artefacto original con APK outputs/apk/v2CoreDev/app-v2CoreDev.apk SHA256 c97ae1aa3f97ae216af687bc1068642d7ee4b69d6ae97427ebc2d7c17235056d. No es instalación en G15 ni certificación de producto.
Reintento focalizado de run 49797346701: intento 1 falló por Maven HTTP 429 durante resolución Kotlin 2.4.10, antes de tests; job 153420150709. Intento 2 job 153422220254 SUCCESS con originales. Sin cambios de código para reintento ni reejecución de otros workflows.
## Alcance y continuidad
Resueltos los 22 rojos de la campaña M4B original (19 preflight históricos, 2 verificadores W01 y 1 aserción obsoleta W01), más 10 verificadores XML desfasados revelados por exact19. No es nueva campaña integral de 103 workflows; las evidencias previas no se invalidan por trámite. Nueve verdes de exact19 preservados sin revisión independiente adicional en este cierre. No quedan rojos conocidos de esta recuperación. Consumir permiso, BLOCKED sin rutas, B7 PASS_SCOPED. Inicio congelado; no main/V4.4/G15/Auto/Noche/W11/producción.
Retomar Finanzas D25 M4C: dinero libre y evolución diaria, reusar fuente W08 y custodia real, no interpolar meses ni usar presentClose como dinero libre, no fabricar datos, mantener separación por moneda; falta contrato explícito de horizonte y cobertura, rutas y auditoría. M4D Atención, movimientos, Plan, refinamiento visual, M5/M6 pendientes. No abrir nuevas rutas funcionales sin READY y alcance autorizado. Writer release esperado 4241.
