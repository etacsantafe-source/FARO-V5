# FARO V5 — W11 · preplan de aceptación separado entre Dot/CI y Moto G15
Fecha: 2026-12-05. Estado: `PREPLAN_DOC_ONLY`, **W11 NOT_STARTED**, permiso funcional `BLOCKED`, ningún APK W11 publicado y ninguna aceptación G15 realizada.
Baseline: W09 `7f2c5026` + W10 `906f1ac1`, checkpoint `128aa592`. Auditoría previa: `docs/v5/FARO_S4_W09_W10_POSTCLOSE_INDEPENDENT_HARDENING_AUDIT_20261205.md`.

## Objetivo y separación de responsabilidades
W11 no es “activar producción”: es aceptación reproducible de la **aplicación DEV aislada** W09+W10 en emulador y después en el Moto G15 físico, offline y con operaciones exclusivamente sintéticas. La decisión sobre V2 productiva, dinero/stock reales, firma/distribución y usuario final será separada y humana. S4 no queda cerrada automáticamente por un Android B7.

### Carril A — Dot, desde GitHub/CI (sin tocar el G15)
1. Recuperar HEAD real, AGENTS, pointer, permiso y writer; abrir W11 B1–B5 diferencial documentado, external B3 verificable, B5 adversarial, guardia y READY **sólo** para rutas necesarias. Evitar reejecución indiscriminada W09/W10.
2. Producción reproducible del **APK de app** DEV aislada, no `androidTest.apk`, con archivo binario descargable como artifact, SHA256 calculado sobre el mismo binario, nombre de paquete `ar.com.faro.alpha.v2coredev`, variante, versionCode, firma/huella de certificado, launcher, permissions, exported/backup, minSdk/targetSdk y ausencia de INTERNET verificados. Si difiere de lo instalado en G15, preparar coexistencia/no-colisión; **nunca desinstalar paquetes existentes por defecto**.
3. CI dirigida sobre el APK exacto: arranque frío sin copias, enrolamiento separado sólo en fixture DEV, navegación/teclado/volumen de contenido/fuente 100/200%, orientación y recreación, titularidad por cuatro módulos, revocación, lectura después del fondo, cobertura parcial W09, recibos W10 sin doble Apply, reinicio controlado/proceso muerto cuando el runner lo permita, ausencia de tráfico/egress y de datos productivos. Reutilizar XML previos, añadir sólo los casos del delta W11.
4. Android API35 y comparación de resolución/ventanas equivalente a G15; prueba de multitarea/split-screen **real** en emulador si se automatiza y es verificable, no asumirla de un simple resize. Semántica automatizada no acredita salida **hablada** TalkBack.
5. Subir artefactos originales: APK binaria, SHA256, manifiesto/badging, origen commit y guardia, XML y logs, matriz PASS/FAIL/NOT_RUN por caso. Liberar writer antes de esperar CI. Al cerrar carril A, emitir estado `READY_FOR_G15` sólo si los checks y la integridad pasan.

### Carril B — Nosotros, campaña física guiada en Moto G15
1. Antes de instalar: usuario confirma package, archivo SHA256 y cómo preservar instalaciones anteriores; backup/no borrado/no instalación sobre package con datos valiosos. Si colisiona, **STOP** y generar paquete DEV separado autorizado.
2. Instalar sólo APK certificada del carril A; verificar app launcher, versión, permisos Android y modo avión/sin Internet. No leer cuentas, inventario ni datos personales: fixture totalmente sintético.
3. En G15 Android 15 comprobar modo vertical/horizontal, retorno de fondo, cierre forzado y relanzamiento, teclado, tamaño de fuente **200%**, drawer, Inicio/Chat, Radar con datos parciales y cobertura, rutas y Review independientes para Cocina/Objetivos/Asuntos/Finanzas. Recibos persistentes y **sin duplicación**; ninguna compra, venta, stock ni pago real.
4. Con TalkBack activado y **audio escuchado por la persona**: foco secuencial, nombre/rol/estado de botón, enlaces y resultados, formularios y diálogos, anuncios sin repetición, navegación por secciones y confirmaciones, legibilidad 200%. Capturar defectos de foco, lectura o acciones; nada de marcar PASS con solo inspección de nodos.
5. Abrir **pantalla dividida del sistema** con otra app inocua; verificar foco, resize, navegación, revocación de permiso al cambiar foreground, vuelta a pantalla completa, recibos, no nueva operación. Comprobar captura del estado mediante informe humano o evidencia explícitamente autorizada, sin incluir datos reales.
6. Matriz sencilla por caso: PASS/FAIL/NOT_RUN, dispositivo/build/versión APK, fecha, pasos, resultado, evidencia mínima sin datos personales. Errores => RED_FIX con permiso y pruebas dirigidas; no repetir lo que ya pasó si el SHA/alcance no cambió.

### Carril C — Cierre final compartido
- **Dot:** validar matriz consolidada contra SHA de APK, artefactos originales, guardias, permiso/seguridad, regresiones dirigidas y compatibilidad de instalaciones; emitir decisión técnica.
- **Nosotros:** certificar gestos físicos y TalkBack *realmente escuchado*, decidir aceptación G15, aprobar o rechazar la entrega final. No delegado a emulador.
- **GO W11:** todos los casos esenciales PASS con evidencia, APK binaria hash-certificada, cero defecto crítico, writer RELEASED y B7 del checkpoint final. **NO-GO:** cualquier prueba física esencial NOT_RUN, fallo de seguridad/permiso, identidad APK no coincidente o cambios sin B1–B7.
- H2 legacy dispatch y H4 protección de rama siguen en seguimiento administrativo separado, sin promover producción automáticamente.

## Entrega inicial autorizada
Este documento **solo organiza** la siguiente etapa; no constituye permiso READY, no ejecuta W11 y no reemplaza futuras auditorías de alcance con las rutas exactas. Preferencia: Dot hace carril A completo y nosotros controlamos B/C, con puntos de entrega comprobables sin pausas arbitrarias.
