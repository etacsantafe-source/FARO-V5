# FARO V5 — W05-A3 / D2B0B2B1 · B7 PASS acotado Linux JDK21, XML4 original

Fecha 2026-11-30. Rama `work/s3-night-20261102`; unidad `S4_W05_A3A1C4J2S1B1D2B0B2B1_SECURE_DIRECTORY_STREAM_TEST_DEV`.
**B7 PASS TEST-ONLY: cuatro pruebas nuevas caracterizan SecureDirectoryStream en GitHub Actions Linux/JDK21.** No es certificación Android, autorización de código funcional ni solución total de TOCTOU.

## B7 — evidencia independiente y alcance exacto
- Preauditoría B1–B5: `docs/v5/FARO_S4_W05_A3_A3A1C4J2S1B1D2B0B2B1_SDS_TEST_B1_B5_20261130.md`, blob `d15b422d79b57f317f72da67ce794c805fd92c2b`, guard `46439481245` SUCCESS.
- Permiso READY test-only exact2 tras guard `46439793757` SUCCESS, parent `464c9d6286783d2983f89fed0c5d36ec0729741f`.
- B6 commit `471a98d16b92ad70ca978fff9e0cbabbdbddf222` cambió solamente:
  - `v5/maintenance/src/test/kotlin/ar/com/faro/v5/maintenance/Sql16SecureDirectoryStreamAnchoringT2Test.kt`, blob `8f2f2e7638a833667fd2dcf80745d2566b359d53`.
  - `.github/workflows/faro-v5-s4-w05-a3a1c4j2s1b1d2b0b2b1-sds-test.yml`, blob `7c31c56d2f622783ae59a834909de8dcea14fe11`.
- Guardia obligatoria B6 `46440088659` completed SUCCESS sobre mismo SHA. CI `46440088943` completed SUCCESS sobre mismo SHA, job `linux-sds-descriptor`; verificó permiso parent, gradle `:maintenance:test --tests ar.com.faro.v5.maintenance.Sql16SecureDirectoryStreamAnchoringT2Test`, y XML JUnit original con conteo exacto.
- Artefacto ORIGINAL `15389292622`, nombre `faro-s1b1d2b0b2b1-original-xml`. ZIP descargado y XML inspeccionado **independientemente** de la conclusión CI; único miembro `TEST-ar.com.faro.v5.maintenance.Sql16SecureDirectoryStreamAnchoringT2Test.xml`. SHA256 XML descomprimido `5b47b96397021fe53d259b97ac56e17328c443bcfc4b68c5e2c982eca85b375f`. `tests=4, failures=0, errors=0, skipped=0`, con nombres exactos:
  1. `s1b1d2b0b2b1ExistingTreeNoCreate()` — árbol preexistente y contenido sintético leído bajo streams seguros, sin nuevas entradas observadas.
  2. `s1b1d2b0b2b1MissingChildFailsClosed()` — no existe `replay-fences`; `NoSuchFileException`, sin mkdir.
  3. `s1b1d2b0b2b1SymlinkAncestorRejectedWithoutTargetMutation()` — `bootstrap` symlink rechazado por `NOFOLLOW_LINKS`, sin contenido añadido al destino.
  4. `s1b1d2b0b2b1DescriptorRemainsAnchoredAfterRootRename()` — el descriptor abierto lee directorio ORIGINAL pese al reemplazo del pathname; la ruta nueva apunta a bytes sintéticos distintos. **El futuro owner debe detectar revocación/cambio de root**, no interpretar persistencia de descriptor como autorización.
- Ninguna prueba usa SQL16 real, records FARO, aplicaciones ni datos productivos. Ningún `src/main`, pointer CAS, WAL, journal, stock, payments o G15 fue cambiado por B6.

## B7 — adversarial, límites y NO-GO
- Este PASS prueba hechos específicos del provider Linux/JDK21, no la implementación del futuro lector. El `FileGenerationReplayFence` real sigue construyendo directorios con `DurableRecordDirectory`; el defecto D2B0B2A continúa en código `src/main`.
- `SecureDirectoryStream` es API dependiente del filesystem provider. La documentación Android no certifica disponibilidad efectiva ni comportamiento real en Moto G15. Ninguna prueba de Android/API35, instrumentación física o TOCTOU bajo adversario concurrente se hizo aquí.
- Los otros constructores con `CREATE`, el callback PRE legacy, `FileLock` advisory, raw lease C4J1, los 5 callsites CAS ID-only y no-replace/crash continúan sin corrección funcional.
- B5 de D2B0B2B sigue **NO-GO funcional**. SQL16 ACTIVE, V2 productiva, Apply/pagos/stock real, Auto/Noche, G15 y main siguen OFF/intocados. No confundir pruebas verdes con un permission switch.
- No repetir D2A XML5, D1 XML4, B1C XML5, B0A XML3, B0B1 XML3, B2A XML3 ni B2B1 XML4.

## B7 — cierre administrativo y siguiente delta
Consumir READY de D2B0B2B1 a `BLOCKED` en commit sólo documental; registrar `last_code_review.result=PASS` de `471a98d16b92ad70ca978fff9e0cbabbdbddf222`, blob SHA de este documento, CI+XML, guard B6; liberar writer. Guardia de commit B7 obligatoria antes de declarar checkpoint final.

**NEXT D2B0B2B2**: B1–B5 independientes para *lector DEV de replay-fences sin creación* y tests negativos, con fallback fail-closed si provider inseguro, preflight de todos los ancestros, identidad root, scope PRE/POST tipado. No abrir READY funcional ni alterar C4J1 antes de B5/guard propio. Más tarde ensayar Android/G15 con autorización separada.