# FARO V5 · UX02-R1 Finanzas visual · B7 PASS SCOPED DEV

Checkpoint de auditoría: 2026-12-12 (Argentina, UTC-03). Unidad: S4_PRODUCT_FIRST_UX02_R1_FINANCE_READ_VISUAL_DEV.
**Veredicto: B7 PASS limitado a ProductFirst DEV en emulador Android API35.**
Código exacto probado: 5171085928033e35e37098ed4581da5cbc18898c. El cambio funcional visual inicial fue 4dcdebe6253a3c06b5eb0701c8a98ea93e19d3d3; este SHA final sólo elimina una recreación artificial adicional de Activity en F04. No se modificaron motores, owners, SQL16, Apply ni la APK productiva.

## B1 · Origen, permiso, identidad y control de escritura

- Autorización humana expresa 2026-12-11 para UX02-R1 solo en tres rutas exactas (FinanceReadView, test Android, workflow UX02). Reparaciones RED_FIX1–5 permanecieron en el mismo alcance, con READY separado por cambio. Este último B6 modificó exclusivamente v5/app/src/productFirstG0AndroidTest/kotlin/ar/com/faro/v5/app/S4UX02FinanceReadVisualAndroidTest.kt, parent READY 0c1a00d943ce18f0f2c04a4c55ec7d720059ea33 (guardia 48894348216 SUCCESS).
- Commit de código 5171085928033e35e37098ed4581da5cbc18898c: guardia obligatoria 48921738474 SUCCESS, sin cuarta ruta. CI original GitHub Actions 48921738545 SUCCESS para el mismo SHA. Writer CAS de la implementación RELEASED época 4063. B7 documental debe cerrar permiso BLOCKED, paths [], y writer RELEASED 4064.
- El test no fabricó un host ni concedió permisos: comprobó el ProductFirst DEV de fuente sintética aislada, selección con gesto explícito y regreso al drawer.

## B2 · Pruebas originales e independencia de la revisión

- CI https://github.com/etacsantafe-source/FARO-V5/actions/runs/48921738545 completó TODOS los pasos SUCCESS: scoped preflight, app+androidTest build, API35 offline, verificador JUnit + PNG + hashes, upload de evidencias.
- ZIP original artifact 16594561538 en https://github.com/etacsantafe-source/FARO-V5/actions/runs/48921738545/artifacts/16594561538, SHA-256 db80532fb1d81918b2cee12732a244475a9c4f1bee59021199a2b82a5532239c (1,838,135 bytes). Se descargó al runtime y se extrajeron y analizaron los originales fuera de la afirmación del job.
- f01-f08-original.xml SHA-256 48b3a62879c3d5f1ffdd6bfa0afb163ee93867727b37d9fdca3c08c6377d0d22: 8 testcase / **8 PASS / 0 error / 0 failure / 0 skipped**, nombres F01..F08.
- p003a-original.xml SHA-256 5f39b902ed118099336eccc40c7d6906e0d221fe74717b6939d342315314bbc4: 2 testcase / **2 PASS / 0 error / 0 failure / 0 skipped**, lectura anual y paquete privado/offline.
- Archivo source-sha.txt dentro del ZIP = 5171085928033e35e37098ed4581da5cbc18898c; api.txt=35; font-scale.txt=2.0; airplane.txt=1; wifi.txt=0. APK ProductFirst DEV SHA-256 2f72f8444b7dbb0e005c24c2b2f90483b8f7d9bc5a2438b39121e65a7fcfea68 (registrado en apk-sha256.txt). permissions.txt no contiene android.permission.INTERNET. apk-paths registra asset ZIP, properties y biblioteca nativa x86_64 del generador de Finanzas DEV; enrollment.properties declara purpose FARO_PRODUCT_FINANCE_ENROLLMENT_V1, operation p003a-product-finance-original, target p003a-product-finance-sql16, sequence 32, bundle hash.
- Cuatro screenshots **reales** (cabecera PNG, resolución 1080×2340, tamaños no vacíos y hashes diferentes), verificadas independientemente al abrir ZIP:
  - finance-empty-dark.png SHA-256 fe6910c93a484bbfe937baf9d200be492875ded95c76b9c714d1876b508a7575.
  - finance-read-dark.png SHA-256 80d3251670333d8c8804abc7ed7466f9e6ae9aaf405cfa8155a63972f3b7993e.
  - finance-empty-light.png SHA-256 c74aa8423199fb1e8cc8c3e005bca714361c1e1d0d4250e151cb6563162d0993.
  - finance-read-light.png SHA-256 a249c501283a022fc13e788cbb1c91ef8f899a810f51a4c136f1e62d4818f127.
- El verificador de CI exige suma 8+2, clases originales, cero fallos, firma/dimensiones de los PNG, cuatro hashes distintos, SHA HEAD y entorno offline. No se recontaron las corridas anteriores RED como resultados nuevos.

## B3 · Evaluación contra alcance acotado

- F01 PASS: no lectura espontánea, selector de ARS/USD y estado inicial correcto.
- F02 PASS: proyección anual autorizada de 12 meses, moneda aislada ARS/USD, negativos y ausencia de información identificados sin fabricar valores.
- F03 PASS: gráfico anual antes de resumen/corte y detalle mensual, ventanas de cierres futuras conservadas.
- F04 PASS automatizado: cambio real entre uiMode nocturno/diurno, validación directa del fondo del canvas chart según tema, capturas antes/después originales. Se retiró sólo scenario.recreate() adicional que interrumpía sesión; el cambio de modo real no se omitió.
- F05 PASS: API35, fuente 200%, viewport ~360dp y acciones mínimas de 48dp.
- F06 PASS: las cinco instancias nativas existentes de controles Review se conservan durante consulta; sin Apply automático.
- F07 PASS: al salir de Finanzas se revoca, al reentrar no redifunde el saldo anterior.
- F08 PASS: paquete DEV exacto, sin permiso INTERNET, sin importes previos al gesto.
- P003A PASS 2/2: regresión anual real de cuenta en fuente sintética, y aislamiento del APK.

## B4 · Observación visual y límite honesto

La inspección humana de los PNG muestra la jerarquía inicial, los botones demo y estilos de ambos temas, **no una evaluación integral de todo el scroll** a 200%. Particularmente, la captura finance-read-dark.png conserva arriba el texto transitorio «Consultando cuenta demo ARS…», aunque el test F04 verificó el valor de cuenta y el chart y terminó PASS. Esto **no certifica el asentamiento de todos los textos de estado ni una UX final pulida**: registrar como observación de acabado/temporización para la siguiente revisión UX, sin cambiar fuentes, autoridad ni aserciones en este cierre. El gráfico puede quedar debajo del primer viewport a fuente 200%. El B7 PASS es de los ocho casos dirigidos, cuatro capturas genuinas y dos regresiones; no supone que la experiencia sea globalmente aprobada.

## B5 · Ausencias y restricciones explícitas

**NOT_RUN / NOT_CERTIFIED:** Moto G15 físico, accesibilidad TalkBack hablada, QA manual usuario, producción, W11, Auto/Noche, cuentas reales y movimientos/Apply reales. No habilitar IA remota ni egress. No llamar G15 PASS. El paquete termina UX02-R1 en DEV acotado únicamente.

## B6 · Dictamen de auditoría y continuidad

Con los 10 originales PASS, guardia SUCCESS y cuatro PNG genuinos, cerrar **B7 PASS DEV SCOPED**. Consumir permiso (BLOCKED, paths []); el próximo trabajo de jerarquía perceptual, estado de carga y scroll de Finanzas requiere B1–B5 diferencial y nueva autorización exacta antes de cambiar otra ruta. Publicar checkpoint documental con writer RELEASED y confirmar guardia del SHA final de cierre por separado. Mantener UX01-R2 PASS sin repetir sus pruebas.
