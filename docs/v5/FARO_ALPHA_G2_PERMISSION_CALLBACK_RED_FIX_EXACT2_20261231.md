# G2 RED_FIX exact2 — callback de permiso
## B7
CI 52888878403 job163735734228 FAILED antes de iniciar Android. Source a9de75d8ed35dc2bfa1beb1d764d308dcdb6e44b, guard 52888878176 SUCCESS, WAIT cf814f4e9ebb7937285073fc158a55debef75f2c guard 52888976937 SUCCESS. Original log 02:51:33: :app:compilePrivateAlphaKotlin NOTHING_TO_OVERRIDE en FaroV5PrivateAlphaActivity.kt:157; compiler declara firma fun onRequestPermissionsResult(requestCode: Int, permissions: Array<String>, grantResults: IntArray): Unit. Artifact original id18298771291, digest API sha256:042ab415e8c13d38b5f3fa8b3f52d2464cea1dd1d911a435fd0812ebaed32348. Native 0/6, no candidato ni publicación. 
## B1
Kotlin callback concreto Array<out String> no coincide con AndroidX ComponentActivity del repo. Otros módulos Kotlin y Java incluidos Workspace/maintenance/surface/platform:android completaron compilación; no inferir PASS funcional.
## B2
Cambio restrictivo: Array<String> exactamente según compilador, sin cambiar lógica de autorización/voz. Workflow verifica exact2 en vez de exact16 para el fix. 
## B3
No reintentar mismo SHA por compilación; no borrar callback ni suprimir error. Usar firma exacta declarada por compilador, mismo comportamiento Android. 
## B4
- v5/app/src/privateAlpha/kotlin/ar/com/faro/v5/app/FaroV5PrivateAlphaActivity.kt
- .github/workflows/faro-v5-private-alpha-g2-chat-dictation-update-directed.yml
Conservar seis originales, build signed79 + test y donor78 original sin recompilar, sin datos reales, sin nuevo alcance. 
## B5
Sin SDK local, syntax delta + preflight real + CI; guard documental y READY separados, writer liberado durante CI. No publicar hasta B7 PASS. Subconjunto literal de USER_EXPLICIT Sentinel_4c30835d31908191bb9735c989222da0 replying Sentinel_aa2ee192cbe08191a259fb07293c4ebc: Autorizo G2 exact16 y publicación si verde. 
