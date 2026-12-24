# Chat D13 M3A — RED_FIX2 exact1 de workflow
Base 4ebdb76820f2c7b0145fd2f1246a123e281d3db3, guard 51485094640 SUCCESS. Código 46888b1082311678047d4f63cfec0e445c6cd968 guard 51485065624 SUCCESS; core/navigation SUCCESS.
## B1
Conservar B1–B5 exact4, autorización Sentinel_05e1cf1a5a448191b289b4e8697ac09f y delta visual 48dp. No cambiar Kotlin ni casos.
## B2
CI 51485065649 build PASS, jobs 159112504492/159112504568 fallan antes de instrumentación (app_sha: unbound variable, ambos). Artifacts originales 17727781765 sha256 d30a6aa5e5ae80a59df3ece12c0aa7682e6f7466b82732b618d82f43a1e104d0 y 17726804017 sha256 36972776efe3003f8d58cbb2113b474bd9fb92fd8cdcb69e255df82151b08197: CRC, fuente y cero XML verificados. Cuatro NOT_RUN; error propio de transformación del script, no evidencia de fallo del compositor corregido. Se reemplazó por error primer bloque preflight en vez del post-UTP, perdiendo hashes y test-install.
## B3
Restaurar íntegro script fase de 3c592c6b1d440b1a8ec33864f00a3522eb744781, modificar solamente bloque posterior al resultado UTP, restringido por anchor; eliminar pipeline redundante de pm path exclusivamente post-UTP y conservar verificador robusto app/test. Mantener wrapper robusto previo, pre/post APK, negativos, preflight, no reinstalar post, timeout. Comprobar diferencial semántico de YAML y scripts completos, bash -n, unbound-variable / assignment antes de uso con comparación exacta del bloque preflight y mock de preflight/post antes de lanzar CI. No relajar ninguna prueba.
## B4
Exact1 dentro autorización exact4 original:
- .github/workflows/faro-v5-product-first-chat-d13-m3a-composer-android.yml
## B5
Cuatro Android inéditos del SHA corregido; verificar hashes app/test y XML, mismos casos y capturas, original rojo conservado. No CI hasta verificar bloque completo. Si rojo repetido misma causa STOP, no iteración ciega.
## B7
RED_FIX 46888b1082311678047d4f63cfec0e445c6cd968; CI 51485065649, cuatro NOT_RUN. No PASS. D0 guard y READY exact1 separado. Mantener G15, producción y Auto/Noche OFF.
