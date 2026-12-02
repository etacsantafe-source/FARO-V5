# FARO V5 · P1 G1B1 · vida de recursos de conexión

## B7 — PASS DEV JVM
- B6 `adb8ef3c059441c7005acbddc25636d427cb1ba2`, tres rutas exactas sobre READY `18d20a7362a6e115112f9ad14989213eee5320e8`; guardias 46822832530 y 46823141813 SUCCESS.
- CI dirigida 46823141882 SUCCESS, artefacto original 15576912317 descargado, ZIP SHA-256 `aaa7ff9600436ca309bfd9334a69d34eac4883ad6c67b29fead679d96fd00a25`. XML de `SqliteConnectionResourceLifetimeTest` SHA-256 `8f373f78ed36f72993c193209a1c5814d22057c30941dfe97231bd87e7673270`. 6/6, sin fallas, errores ni omitidas.
- Cinco conexiones SQLite reales con descriptores Linux observados antes/después y reapertura readonly; statement vivo bloquea el destructor hasta drenaje explícito, doble close idempotente; prepare SQL rechazado sin reserva residual; fallo al finalizar o al cerrar mantiene incertidumbre; preparación y cierre concurrentes se serializan sin adelantar el destructor.
- Primitiva autónoma en `kernel:contracts`, sin cambios de dependencias. Los cinco stores del producto y los probes temporales aún necesitan la adopción del diferencial siguiente. Este B7 no certifica G1B, transferencia de lease, API35 ni SQL16 activo.
