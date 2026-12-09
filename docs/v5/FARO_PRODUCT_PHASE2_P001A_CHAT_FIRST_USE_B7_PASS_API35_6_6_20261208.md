# FARO V5 · PRODUCT FIRST P0-01A · B7 PASS DEV API35 6/6 — cierre integral diferencial
Fecha local: 2026-12-08 (Argentina). Unidad: `S4_PRODUCT_FIRST_F2_P001A_CHAT_FIRST_USE_ENTRY_DEV`.
Alcance: DEV aislado productFirstDev, sólo Chat primer uso. NO G15, W11, V2 productiva, pagos, owner financiero ni Auto/Noche.

## B1 — Evidencia exacta de código y ejecución
- B1–B5 originales `docs/v5/FARO_PRODUCT_PHASE2_P001A_CHAT_FIRST_USE_B1_B5_20261208.md`, guardia 48185215101 SUCCESS (SHA ee6271f2).
- READY acotado a 3 rutas en commit `fadd3f6704ab085aca01111f7b5164a28d5a6858`, guardia 48204128959 SUCCESS.
- B6 original `6318a74ad5fc54ab48cdeaa77198ce93c332eb70`: 3 rutas exactas, guardia 48204594942 SUCCESS, compilación y manifest PASS, CI 48204595130 FAILURE por A03 (5 casos sin fallo/1 timeout de test); B7 RED_FIX documentado en `docs/v5/FARO_PRODUCT_PHASE2_P001A_B7_RED_FIX1_20261208.md` y permiso independiente READY en `f378bacb5fb4f816f35b5025829cbb713ab00cff`, guardia 48205950114 SUCCESS.
- RED_FIX1 funcional final `a59f665f94454c9a9c65ca075922d6084be570ef`: SOLO modifica `S4P001AChatFirstUseAndroidTest.kt` y su workflow, no Kotlin de producto. Guardia B1–B7 48206197020 SUCCESS, CI específica 48206196989 SUCCESS. Dos archivos, ambos dentro de las tres rutas aprobadas, permiso padre READY y `last_code_review.RED_FIX` verificado.
- `productFirstDev` empaquetado `ar.com.faro.alpha.productfirstdev`, versión 66 `5.0.0-dev-productfirstdev`, SHA-256 APK `c0dca8364fe4640b8a76c7c587b5e1b73373d15557fe628055e4883902fbde17`.
- Artefacto JUnit ORIGINAL `16237643659`, `faro-p001a-original-android-xml-and-manifest`, SHA-256 ZIP `73c3f7f9a9c3743ad6ca76957988d1c87c2981a18ef6d0c9be9be01248bc5c09` (2354 bytes); `source-sha.txt` dentro del ZIP = `a59f665f94454c9a9c65ca075922d6084be570ef`.

## B2 — Comparación: no reabrir lo certificado
El G0 Chat-first original sigue certificado DEV 14/14 en CI 48117897806. No se repitió esa suite. P0-01A añade estado vacío humano con botón `Empezar una conversación` fuera del drawer, sólo si Workspace canónico Ready sin ID activo; `selectChat(true)` existente maneja create, CAS/timeout incierto y owner. Ninguna respuesta IA ni composer falso. P0-01B D08 de reutilización elegible, siete recientes/fijados/drafts de recorrido completo sigue pendiente de aceptación y NO se reclama cerrado.

## B3 — Alternativas y defectos
A03 inicial falló por timeout al buscar CTA durante la inyección de host sintético previa a la apertura asíncrona del Activity real; fue una hipótesis de carrera de prueba. RED_FIX1 exige menú real antes del montaje sintético en A03/A04; no cambia owner ni comportamiento productivo. Con el nuevo SHA, A03 pasó su control del estado busy, segundo gesto y un único create. No se desactivaron aserciones ni se inventaron datos.

## B4 — Solución conservada
Se reutilizan Shell, Workspace, SelectionPort, Timeline y Composer existentes. Sin otra raíz, route o estado durable, sin habilitar Finance/Objetivos/Asuntos ni grants extra, sin modificar Activities W11/G15. Botón con min48dp, semántica y layout desplazable; Loading/Failed/Unbound no crea ni habilita un editor falso. Retorno y recreación leen selección real.

## B5 — Auditoría adversarial diferencial
La suite Android del SHA `a59f665...` se ejecutó en emulador API35. Descargué el ZIP original y verifiqué fuera de CI el digest y el XML original:
- suite `tests=6 failures=0 errors=0 skipped=0`, 6 nombres únicos, clase exacta `S4P001AChatFirstUseAndroidTest`, 6 testcases sin etiquetas failure/error/skipped;
- A01 estado inicial y CTA fuera del drawer; A02 selección real + mensaje local; A03 escritura única con selección ocupada; A04 faltante/error sin escritura; A05 vuelta desde Inicio y recreación sin chats duplicados; A06 semántica y altura mínima con fuente 200%;
- CI verificó por separado paquete, fuente SHA, compilación/manifest y XML exactamente seis con `P001A_PRODUCT_FIRST_ANDROID_API35_B7_PASS 6`.
Se conserva el resultado W05 histórico que disparó por scope compartido, sin atribuirlo a este cambio ni alterar workflow ajeno. No se auditó TalkBack hablado en G15 ni UX final integral.

## B6 — Resultado funcional
El estado vacío Chat-first está implementado en `v5/surface/src/main/kotlin/ar/com/faro/v5/surface/FaroV5ShellNavigation.kt` desde `6318a74ad5fc...`; el test harness fue corregido acotadamente en `a59f665f...`. CI de la unidad `48206196989` y guardia `48206197020` ambos SUCCESS.

## B7 — PASS DEV SCOPED Y CONSUMO
**P0-01A B7 PASS DEV SCOPED · Android API35 6/6 XML originales y APK/source SHA verificados.** No equivale a Chat producto final, P0-01B/P0-02, G15 ni S4 global. Consumir permiso a BLOCKED paths[], mantener B1–B5 históricos y la auditoría B7 aquí como evidencia `last_code_review.PASS`; checkpoint apunta a la próxima unidad P0-01B B1–B5/READY propio. Writer CAS debe quedar RELEASED (época esperada 3657), revalidar contra remoto al cierre y guardia documental SUCCESS antes de declarar turno FIN.
