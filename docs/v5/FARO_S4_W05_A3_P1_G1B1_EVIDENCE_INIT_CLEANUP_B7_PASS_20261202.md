# FARO V5 · P1 G1B1 · saneamiento de constructores Evidence DEV

## B7 — PASS DEV JVM
- B6 `dd914d47eb7830d939c5156aeef68f6e94c9dd0e`, padre READY `4e82236011e5a6b4ff7cd77c107bf9ddf9b093e9`. Cuatro rutas exactas, guardia READY 46821085345 y guardia de código 46821783488 SUCCESS.
- CI dirigida 46821783486 SUCCESS. Artefacto original 15574624784, descargado y comprobado contra su digest SHA-256 `b2e18b42b625948e58d45ab1c5f51406e1c29f665deae3af06f73ea5539e9172`. Seis XML, 45/45, sin errores, fallas ni omitidas.
- `EvidenceConstructorCleanupT2Test` 7/7, SHA-256 `324dca0cf1e8e52d93c60964345200302d1519bfc0501efc2d22c529557a0423`. Admisión denegada para ambos stores y bandera inválida de Commercial con cierre único y reapertura real, fallo de schema tras open en ambos, fallo de open sin intentar cierre y conservación de identidad del error de admisión con exactamente un suppressed en ambos.
- Regresiones 38/38: `EvidenceMaterialAdmissionT2Test` 4, `WebEvidenceStoreTest` 7, `CommercialEvidenceT2Test` 9, `CommercialEvidenceTypedTermsTest` 9 y `CommercialEvidenceStagedTypedBackupTest` 9. Incluyen escritura/lectura y recuperación de datos persistidos, gate, schema1 y schema2.
- Permiso de esta unidad consumido. El cierre aquí evaluado es el de la conexión Kotlin ante error de inicialización. El gate puede denegar después de que open haya tocado el archivo. La transferencia de la exclusividad y el cierre físico de los cinco almacenes siguen pendientes. SQL16 ACTIVE, V2 productiva, pagos, stock real y Auto/Noche OFF.
