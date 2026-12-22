# FARO Cocina M4B2B — B7 PASS SCOPED DEV — 2026-12-22

## B7
CLOSED_SCOPED_DEV: medir sobrantes explícitos, consumir comida preparada y Undo exclusivamente por recibo (MENU sintético, sin segundo débito de ingredientes). Exact12 original f3a52602de682862312a15abfa203064f8ae58eb; RED_FIX exact3 e69ab6dfd14040a5b371622efaf881fbcf0d27ee, WAIT cf2a6b594bb392332e87302e009df515bfa66024. El RED_FIX corrige la frontera PENDING/APPROVED sin ampliar compromiso ni autoridad de Workspace, y permanece en las doce rutas autorizadas. No Finanzas, Inicio, diseño aprobado, datos reales, producción, G15, Auto/Noche.
 
CI aislada 51036722046 intento 2 SUCCESS, nueve jobs SUCCESS. Auditoría independiente de los nueve ZIP originales de ejecución y los tres ZIP de APK sellados: SHA-256 comparada con GitHub, CRC, XML nominales y sin error/failure/skipped, sin duplicar XML copiados, manifest SHA y bytes reales de los tres pares app/test extraídos de tar, origen exacto e69ab6dfd14040a5b371622efaf881fbcf0d27ee, fixtures y propiedades/bundle hash coincidentes y variantes distintas. APK local/device/pull y tamaños antes/después coinciden en 8 lanes; 6 positivas API35 offline (airplane 1, WiFi 0), preflight PASS, 100/200. 59 PNG de 1080x2340 originales (54 positivos + 5 negativos); hash positivo cotejado con evidencias. JVM 29 maintenance + 6 generation +24 reality +101 surface =160/160. Android 4 read +6 recipe-prep +3 food a cada escala, 3 negativos sin Cocina, 2 read-only sin MENU =31/31. TOTAL 191/191. 
Guardias READY 51035977619, código 51036722032, WAIT 51036737102 SUCCESS. Primer CI 51033307288 24 PASS/5 FAIL en aprobación PENDING; no sumar sus resultados. Intento 1 de RED_FIX 51036722046 falló antes de compilar por HTTP429 Maven (job 157574300431, original 17536533830 digest db59d2df81a3c0b1f1b27f13cd74a435a8108a902c44b0b2ae29a5d867e6f7a0 metadata/log), rerun sólo job afectado mismo SHA; intento 2 SUCCESS. No cambiar funcionalidad por falla de terceros.

### Originales verificados
| ID | SHA-256 ZIP | Alcance |
|---|---|---|
| 17540700469 | 4ec65a2f0c806d25f52117f7f91ef195776585fa3e952f7b1bac118ff0f5d03e | faro-cocina-m4b2b-connected-food-originals-1.0-2 |
| 17540226844 | 6fae6b74092a2b4bc2624d78ae57a49c4f085b53565178f30cbeba7f782f07fb | faro-cocina-m4b2b-connected-recipe-prep-originals-1.0-2 |
| 17540171574 | 8ac0121d7433624042237766bf1bee4dcad81ec77cd0eae8058a4d9025e8c0d0 | faro-cocina-m4b2b-read-only-originals-2 |
| 17539987358 | af0a566d2d06da7e8bcccdcd7a913a4c61d34e1eb835a4679a5d1788c71e60e1 | faro-cocina-m4b2b-connected-recipe-prep-originals-2.0-2 |
| 17539966520 | e94fbe2e4c9f341b6688e1159d39d8f3a7cc19dc2369d84c606d8a24ac519cd9 | faro-cocina-m4b2b-connected-food-originals-2.0-2 |
| 17539936386 | 26c5e013ad7428eee29d920860efbe1670da479d4525bafb99bc68ac171d98c3 | faro-cocina-m4b2b-connected-read-originals-1.0-2 |
| 17539577099 | e9184ce6e292bdb2f81b865cbe026d1daf31362e835a8da28770b89946fd742d | faro-cocina-m4b2b-build-originals-2 |
| 17539501339 | a0ac6ac2c952d9f7b94a60dcf5b6ab9400588689845faab54b5e2cccf659712e | faro-cocina-m4b2b-negative-51036722046-2-e69ab6dfd14040a5b371622efaf881fbcf0d27ee |
| 17539486953 | 549f4ac2a5cf4339d380b5306b88e7ee4d0df3a3982ce303231fd6a70eed7202 | faro-cocina-m4b2b-connected-read-originals-2.0-2 |
| 17539411393 | baa6bf3d4873272f56304eec7bf7722901da73b88da62ec3ad90090464cd7e09 | faro-cocina-m4b2b-positive-51036722046-2-e69ab6dfd14040a5b371622efaf881fbcf0d27ee |
| 17539167320 | d75515d25e2de7274ae77e3eb48e8e9fcbe3412a9ffb9194408fdb907ba56acb | faro-cocina-m4b2b-negative-originals-2 |
| 17538861484 | 5bdddd8e6fa366817739daa622c2727d4b3c8f4305a466719e0bd29937eda7f1 | faro-cocina-m4b2b-read-only-51036722046-2-e69ab6dfd14040a5b371622efaf881fbcf0d27ee |

### APK verificados
- negative: app 45370feae111f48378a2f0bcda697564ce0100f58ccf538b817a7fa144d14507, test 5dc6a55583e4570ecafe427b1b4b434565d934a6310d9959cd11df98409db337.
- positive: app b9de3662f45aaa74291013afd75605fd2418287762ff3af267a8bf09271123cb, test 5dc6a55583e4570ecafe427b1b4b434565d934a6310d9959cd11df98409db337.
- read-only: app 4f7fbaf7c20067f1ef2f05789cf42048d27e7adfea5424b38e6e84aca45ce8a4, test 5dc6a55583e4570ecafe427b1b4b434565d934a6310d9959cd11df98409db337.
Los tres test APK idénticos; tres app APK distintos. El read-only guarda etiqueta de transporte "negative" en variant.txt (familia negativa), pero contenido exacto read-only cotejado: incluye asset Cocina lectura y excluye MENU; variante sin Cocina excluye ambos; positiva contiene ambos.
 
### Límites y continuidad
No acreditar M5/M6 global; no G15 físico ni muerte real proceso Android posterior a COMMIT; recuperación JVM tras fallo de acknowledgement y revocación Android verificadas. Expiración/foco por destino anteriores pendientes de verificación integral M5. Cuatro incidentes históricos W02-E y W03-G Radar timeouts, A4 N015 XML antiguo, W05-A2D1B preflight antiguo NOT_RUN siguen OPEN. Preservar certificados anteriores sin repetir. Siguiente M4C abastecimiento: preauditoría READ_ONLY y alcance literal nuevo, autorización y READY separado. M5 integral y M6 pendientes; Finanzas e Inicio congelados. No nuevo permiso. B7 scoped DEV, writer RELEASED tras CAS.
