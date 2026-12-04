# A3D · RED_FIX de selección de tarea Gradle

## B7 — RED_FIX, no PASS
Código 08342a3e32bf4dec5acdd09e2a073d07e1028b10; guardia 47253228778 SUCCESS; [CI 47253228850](https://github.com/etacsantafe-source/FARO-V5/actions/runs/47253228850) falló antes de compilar/ejecutar: Gradle no expuso :app:testV2CoreDevUnitTest. La variante de tests W05 está condicionada por -PfaroW05AndroidTest=true, ver build.gradle.kts y workflow A2E certificado. Sin XML ni APK. Corregir sólo workflow para habilitar la variante y usar un worker como en A2E, sin tocar código funcional ni bajar criterios. Repetir A3D desde JVM y luego Android. W05 sigue OPEN.
