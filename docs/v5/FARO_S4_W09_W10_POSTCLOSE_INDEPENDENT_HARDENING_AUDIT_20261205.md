# FARO V5 — W09 + W10 · auditoría adversarial independiente posterior al cierre
Fecha: 2026-12-05. Unidad: S4_W09_W10_POSTCLOSE_INDEPENDENT_HARDENING_DOC_ONLY.
BASELINE exacto: `128aa592a42166b5dbb3859c931beb9bef87070d`. No reabrir B7 anteriores ni ampliar alcance.

## B1 — Evidencia comprobada en esta auditoría
- HEAD remoto al inicio: `128aa592`; `AGENTS.md`, continuidad y permiso inspeccionados. Permiso `BLOCKED`, rutas vacías; escritor remoto `RELEASED` epoch 3588 antes de adquirirlo para esta publicación DOC_ONLY.
- W09 cierre GLOBAL sintético DEV: código `7f2c5026a2288cf0c7376debfcc5829a76eed31c`; Android API35 CI `47524285698` SUCCESS, artefacto `15934228840`; guardia código `47524285887` SUCCESS; caso dirigido `integralSyntheticRadarCapsHomeAndKeepsExactMatterSeparate`. Informe final `FARO_S4_W09_GLOBAL_RADAR_B7_FINAL_DEV_20261205.md` registra XML original 1/1, 0 fallos/errores/omitidos, SHA256 `307a2449ced7335b17727a1710e0e101491d93ddb94ff77c2f14ac6f9cf0f93d`.
- W10 cierre GLOBAL sintético DEV: código `906f1ac182e248f97a9c03bd6b2d57cd5f72d254`; Android API35 CI `47574579443` SUCCESS, artefacto `15955832910`; guardia código `47574579467` SUCCESS; cierre/checkpoint `128aa592`, guardia `47575343388` SUCCESS. Caso dirigido `fourIndependentSyntheticReceiptsSurviveOfflineNavigationAndRotation`; XML original 1/1, SHA256 `8d14680fecf3b414f1a271d4c06c5a6029633abe8966a7f9acb982909a382251`.
- Inspección independiente efectuada: GET de las dos ejecuciones y sus jobs/steps, logs completos de ambos jobs, disponibilidad de los dos artefactos (no expirados), fuente de W10Q Android y autorización nativa W09, documentos B7 y árbol de archivos. Las comprobaciones del workflow sobre XML/caso/ausencia de fallo y badging APK constan SUCCESS en logs. **No se descargaron/rehashearon los ZIP en este turno**: hashes anteriores provienen de B7 y de las publicaciones originales; no confundir con un segundo cotejo de bytes.
- No existe archivo autónomo de auditoría *post-cierre* de W09 en el árbol de HEAD auditado; sí el cierre B7 de W09. W08 sí tenía auditoría post-cierre. W10 también carecía de una auditoría independiente antes de este turno.

## B2 — Invariantes y límites reexaminados
- W09: lector efímero, Radar con cobertura parcial honesta y máximo cuatro hallazgos deduplicados; fuente Finance y selección comercial con authorities independientes; consentimiento nativo W09 valida app DEV/UID/raíz privada/puntero, exige control adjunto y visible, expira en 30 s, revoca al PAUSE/DESTROY y produce read fence. El caso E3C2D comprueba Inicio/Chat/Asunto exacto sobre copia sintética; no supone lectura de otras instalaciones.
- W10: la prueba integral opera con copias sintéticas W09 y Review W10 físicamente distintas en sandbox, comprueba cuatro autorizaciones y reviews humanas de test, IDs de recibos distintos, doble dispatch sin duplicado, cuatro attempts/receipts, lectura nuevamente autorizada tras rotación/recreación y preservación de cinco DB/WAL de W09 por hash. Objetivos/Asuntos/Finanzas no se divulgan en Chat; Finanzas presupuesto no mueve dinero; Cocina no consume stock; sin outbox ni INTERNET de la APK DEV.
- La recreación de Activity de W10Q **no es inyección de muerte del proceso**. Los escenarios de ventana COMMITTED/UNKNOWN se certificaron por paquetes W10L/M3/N3/P1 en sus scopes históricos; no sustituyen aceptación física end-to-end.
- Los ZIP originales de W09/W10 contienen XML y metadatos APK (badging/hash), **no APK binaria instalable**. El paquete para G15 sigue pendiente.

## B3 — Hallazgos adversariales y severidad
1. **H09-10-01 MEDIO, consistencia documental: CORREGIDO en esta publicación.** El campo principal `next` del puntero conservaba “W09 READ_ONLY; H4 proposed no activation” aunque `w09` ya documentaba W09 GLOBAL y W10 GLOBAL. Rectificar sólo el indicador de continuidad, conservar el historial y W11 bloqueada.
2. **H09-10-02 LÍMITE, no fallo confirmado:** no hay evidencia de TalkBack **hablado**, pantalla dividida del SO ni instalación física Moto G15. No elevar pruebas de semántica/48dp/200% a aceptación de accesibilidad humana completa.
3. **H09-10-03 LÍMITE, empaquetado:** falta publicar un APK DEV binario verificable para W11, con SHA256, package/variant/manifest/identidad, origen reproducible y validación antes de instalar. La huella reportada del APK previo no aporta su contenido.
4. **H09-10-04 LÍMITE, recuperación física:** W10Q valida Activity recreation y los B7 específicos prueban ventanas de recuperación; en W11 se deben contrastar cierre forzado, relanzamiento, duplicación de recibo y revocaciones en una instalación real sintética aislada, sin inferir PASS de la rotación.
5. **H09-10-05 ADMINISTRATIVO, separado:** H2 workflows antiguos y H4 required-status efectivo de GitHub permanecen sin sello administrativo final en AGENTS. No afirmar que la rama está protegida ni fusionar este asunto con un bug funcional W09/W10.
- No se identificó **un defecto funcional nuevo reproducible** de W09/W10 en el alcance observado. Este dictamen no equivale a auditoría de cada línea de S4 ni a prueba de ejecución física.

## B4 — Correcciones, evidencia necesaria y decisión
- **Corrección aplicada:** actualización DOC_ONLY de `next` y marca de auditoría en el puntero, más esta auditoría y plan de W11. No tocar permisos BLOCKED, Kotlin, manifests, workflows, owners, main ni V4.4.
- **No fabricar cambios funcionales sin bug reproducible:** alternativas descartadas: rehacer B1–B7 ya PASS, reejecutar matrices globales completas, conceder READY general para W11 o reemplazar evidencia original por simulaciones declarativas. Alternativa elegida: cierre diferencial documental y plan de pruebas nuevas por riesgo.
- Los límites H09-10-02/03/04 pasan como **criterios de entrada de W11**, no como regresiones falsas de W09/W10. La continuidad de S4 global queda abierta hasta aceptación final.
- Antes de **cualquier** B6 W11, ejecutar B1–B5 específicos/diferenciales, B3 externo verificable (Android accessibility, multitarea, package management y estrategias de prueba offline) y B5 adversarial; guardia de preauditoría SUCCESS, READY por rutas exactas, writer CAS y B7 original. Plan: `docs/v5/FARO_S4_W11_SPLIT_DOT_G15_ACCEPTANCE_PREPLAN_20261205.md`.

## B5 — Dictamen y no-go
**GO para conservar W09 GLOBAL_B7_PASS_DEV y W10 GLOBAL_B7_PASS_DEV sin reabrirlos.** Auditoría post-cierre: `PASS_DIFFERENTIAL_DOC_ONLY_WITH_W11_ACCEPTANCE_LIMITS`, sujeta a verificar commit documental, guardia por SHA y writer RELEASED. **NO-GO** para afirmar G15, TalkBack hablado, pantalla dividida, proceso muerto en W10Q, APK final de usuario o cierre global S4. W11 expresamente NOT_STARTED/BLOCKED hasta orden y permisos propios.

## B6/B7 — Verificación documental
Sin cambios funcionales ni JUnit nuevos. Cierre de este informe requiere: commit DOC_ONLY en HEAD real; guardia protocolo del commit SUCCESS; writer remoto RELEASED con epoch posterior. Si falla alguna condición, el resultado administrativo es PENDING, no PASS.
