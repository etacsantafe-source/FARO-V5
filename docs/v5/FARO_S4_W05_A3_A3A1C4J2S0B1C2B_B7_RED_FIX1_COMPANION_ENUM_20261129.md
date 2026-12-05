# FARO V5 — W05 A3A1C4J2S0B1C2B · B7 RED_FIX1 compilación enum Companion
Fecha local: 2026-11-29. Rama `work/s3-night-20261102`. Unidad `S4_W05_A3A1C4J2S0B1C2B_SQL16_BORROWED_ROOT_PRE_POINTER_WITNESS_DEV`.

## B7 — RED_FIX verificado, no PASS
- Parent READY exact5 `ad448614f03341833ed636f1b0ea5ae31cd0cacf`, guard `46321172456` SUCCESS. B6 commit `7f40af94306facdf3fed9b7e0a6877202290360b` cambió exactamente 5 rutas autorizadas, guard código `46321458767` SUCCESS.
- CI dirigida `46321458768` COMPLETED **FAILURE**, job `141530289956`; logs originales: `:maintenance:compileKotlin` SUCCESS, `:store:generation:compileKotlin FAILED`, Kotlin `UNRESOLVED_REFERENCE 'Sql16ActiveCompatibleReadStatus'` en `FaroV5Household16Evidence2DevJournaledCutover.kt:186`. BUILD FAILED (1m50s). No se llegó a JVM, XML nuevo 14/14 NOT_RUN, C1 12/12 NOT_RUN, artifact original NO EXISTE.
- Causa acotada: el enum está declarado en `FaroV5GenerationStoreGraph.Companion`; el nuevo método C4J1 escribió `FaroV5GenerationStoreGraph.Sql16ActiveCompatibleReadStatus`, omitiendo `.Companion`. El test histórico C1 ya usa `FaroV5GenerationStoreGraph.Companion.Sql16ActiveCompatibleReadStatus`.
- Solución limitada RED_FIX1: cambiar sólo esa referencia a `FaroV5GenerationStoreGraph.Companion.Sql16ActiveCompatibleReadStatus`. El workflow de B6 impone artificialmente que cada nuevo commit cambie 5 rutas. Un RED_FIX de dos rutas precisa ajustar su propio paso de preflight a permiso READY **exact2** y diff exact2; mantener test dirigido 14 más regresión 12, chequeo XML y artifact sin otros cambios.
- Rutas funcionales de RED_FIX1 (subconjunto de las 5 previamente auditadas):
  1. `v5/store/generation/src/main/kotlin/ar/com/faro/v5/generation/FaroV5Household16Evidence2DevJournaledCutover.kt`
  2. `.github/workflows/faro-v5-s4-w05-a3a1c4j2s0b1c2b-borrowed-root-pre.yml`
- Prohibidas otras rutas, nuevas APIs, otro algoritmo, cambios de fase, puntero, stock real, pagos, SQL16 ACTIVE, V2 productiva o Auto/Noche. Último código sólo puede continuar si `last_code_review` certifica `RED_FIX` del SHA exacto, nuevo READY de la misma unidad, cinco B1–B5 válidos, guard documental SUCCESS, y preflight de las dos rutas en parent. No inferir CI positiva.
- B5 adversarial mantiene los casos 14 nuevos más C1 12; tras corregir compilación evaluar tests reales, documentar si hay otro error sin saltar B7. No reejecutar migraciones certificadas como trabajo propio; sólo C1 como regresión de código modificado.

**Disposición:** B7 RED_FIX1 validado por logs de compilación. B6 anterior no PASS. Se autoriza intentar reparación de dos rutas después del guard y permiso, no activar funciones reales. Writer debe quedar RELEASED después de publicar documentación.
