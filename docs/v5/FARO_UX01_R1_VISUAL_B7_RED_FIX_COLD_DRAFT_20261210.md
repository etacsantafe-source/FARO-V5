# UX01-R1 · Verificación fría diferencial
## B7 · RED_FIX
`927f1cc7265857d0d4d4dfb168139f7cc8f8650d`, guardia 48696363264 SUCCESS. [CI 48696359580](https://github.com/etacsantafe-source/FARO-V5/actions/runs/48696359580): intento 1 HTTP 429, no tests; intento 2 compilación y V01–V08 **8/8 originales**, cuatro PNG originales y APK instalado de hash exacto. [ZIP 16480260753](https://github.com/etacsantafe-source/FARO-V5/actions/runs/48696359580/artifacts/16480260753) SHA-256 `0effe539f8aef127b008366cc8b132e2de86e82e291d4790276ceaaec56f7cfd`, verificado. El paso extra de arranque frío quedó rojo: PID 4060→4103 y el XML mostraba un editor vacío, sin anclar la selección al ID del borrador. No demuestra pérdida, no autoriza cambiar selección/arranque y no permite declarar B7. Regresión X03 explicit consult 48696359168 SUCCESS y S3 directed surface 48696359191 SUCCESS en este SHA. W02-E y W03-G del primer B6 reproducen timeouts anteriores (48632785478 y 48657093068 a las mismas líneas); W05-A2D1B no ejecutó prueba por desajuste de su unidad con READY.
## B1 · Originales y contrato
Usar ZIP original citado, contrato UX01-R1 y B1–B5 previos. Mantener las pruebas y capturas; falta demostrar reapertura en el proceso nuevo con identificación independiente.
## B2 · Delta TEST/CI
Conservar código del producto byte a byte. En V07 registrar el ID canónico y marcador del borrador sintético. Tras force-stop y sin borrar datos, un test complementario leerá el mismo borrador del owner, lo abrirá por la fila exacta del drawer y verificará texto, selección y que no se duplicó. Su XML será separado de la matriz V01–V08.
## B3 · Alternativas
No desactivar el check ni usar la primera conversación visible como identidad; tampoco cambiar orden/arranque P0 o manipular SQLite mediante shell. Reusar superficie, Workspace y patrón G5A de originales por fase.
## B4 · Dos rutas ya autorizadas
- `v5/app/src/productFirstG0AndroidTest/kotlin/ar/com/faro/v5/app/S4UX01R1VisualAndroidTest.kt`
- `.github/workflows/faro-v5-product-first-ux01-r1-visual-android.yml`
## B5 · Preauditoría
Guardia y READY exacto nuevo. Real Android API35 aislado, font 200%, sin datos reales ni red en APK. Exigir identidad y contenido frío, 8/8 más una comprobación explícita, originales de ambas fases, cuatro PNG y CI SUCCESS al nuevo SHA. No volver a tocar producto, W11, G15 ni los motores de P0.
