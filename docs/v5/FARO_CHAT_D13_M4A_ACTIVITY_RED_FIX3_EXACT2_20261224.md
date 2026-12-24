# Chat M4A RED_FIX3 exact2 — sólo A01, conservar 7 PASS
Base dda308624fa7697bd13c033a1fdebd922fcecf5f guard 51507397255 SUCCESS; fuente f0fbd7eed7d67a79cf8fc9a6a6d03f38f5f56aa0 CI 51507371471 FAILURE 100, SUCCESS 200/build.
## B1
Reutilizar exact9, no cambio de producto, owner ni permisos.
## B2
Original 17737920488 sha256 a041eb151de5c2fb3db9e149ff8c45c1f748ebd23b1073243fe188eea2046269: A02 font200 1/1 PASS; seis JVM originales PASS, comprobados CRC y verificador exacto Android local, pre/post full app/test, API35, avión1 wifi0, font2, tres PNG distintos. APK app e2359e4fddba9cb915253d93041642f2c661cfd13acc1db3e6fa906c53dbd80f test a39e0afdc1532a290a3b3a48c5647b41057e54b2181216e4212e83b9ee0c6014. A01 100 XML FAIL 17737402475 sha256 90f4de0df30c11d458431aed62b811d7bc76422ec56b5ca0d19b9efa55eacbbe: después de mensaje aceptado, click Más pierde nodo TestTag d14-nav-MORE entre localizar y tocar, IME onShown/onHidden/cancel concurrentes en logcat; no fallo del contrato de lectura. Primera captura empty presente. Build originales 17736847519 sha256 d57ac9349917e2abb123225ed9e2bdc5550e951ce6634572e13d0251ca044696.
## B3
Sólo A01: estabilizar navegación después de envío/IME mediante esperar foco real, teclado oculto y Más visible durante varias muestras consecutivas antes de pulsar. No sustituir el gesto ni reintentar clic ambiguo. Helper dedicado usado únicamente por A01, A02 intacto. CI sólo 100 A01, conservar 6 JVM y A02, verificar delta app fuente y casos previos intactos.
## B4
Exact2 subconjunto autorizado:
- v5/app/src/productFirstG0AndroidTest/kotlin/ar/com/faro/v5/app/S4ChatD13M4AWorkspaceActivityAndroidTest.kt
- .github/workflows/faro-v5-product-first-chat-d13-m4a-workspace-activity-android.yml
## B5
Mismos A01 oráculos de empty, un mensaje, otro chat, 50 límite, cobertura, no draft/Reality, resumen y PNG. CI 100, logs y hashes; no repetir A02/JVM ya verificados si no delta.
## B7
RED_FIX f0fbd7eed7d67a79cf8fc9a6a6d03f38f5f56aa0. 7 originales PASS, A01 FAIL; no B7 global.
