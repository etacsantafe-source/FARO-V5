# FARO V5 W05-A3A1B · RED_FIX de rutas de disparo CI

## B7 — RED_FIX

SHA `08d06ab7a189fd92269639b29dd8d6c3b6b07057`, guardia 46197335143 SUCCESS. El import se corrigió pero la suite dirigida no se disparó por SHA. Las tres entradas Kotlin de `on.push.paths` del workflow V13 declaran por error el paquete `ar/com/faro/v5/store/generation`, mientras que las fuentes y el permiso usan `ar/com/faro/v5/generation`. No hay Gradle ni XML nuevos en este SHA.

El delta B1–B5 se limita a normalizar esos tres filtros para que coincidan exactamente con las rutas READY ya aprobadas. El commit del workflow activa CI a su SHA e incluye el import corregido de su ancestro. El cambio se mantiene dentro del READY exact4 y no altera suites antiguas, el codec o los límites de la unidad. A3A1B sigue pendiente y A3A1C permanece bloqueado hasta B7 PASS.
