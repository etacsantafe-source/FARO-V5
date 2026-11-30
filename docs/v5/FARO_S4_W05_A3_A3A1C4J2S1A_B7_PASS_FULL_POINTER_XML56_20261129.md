# FARO V5 — W05 A3A1C4J2S1A · B7 PASS full pointer recovery policy DEV

Fecha local 2026-11-29. Rama work/s3-night-20261102. Unidad S4_W05_A3A1C4J2S1A_SQL16_FULL_POINTER_RECOVERY_POLICY_DEV.
**B7 PASS SCOPED DEV — 56/56 JUnit originales**, sólo clasificador de recuperación READ_ONLY. NO habilita SQL16 ACTIVE, CAS/rollback real, journal transition, material writes, Apply, stock real, pagos, V2 productiva, Auto/Noche ni Moto G15. S1 global y A3 global siguen OPEN.

## B7 — evidencia independiente, SHA exacto

1. S0B1C2C antecedente ya certificado: SHA d9331a8787c703d81d419b6c229083fdec7c25d9, CI46324791359, XML58/58; no duplicar. S1 master B1–B5 en docs/v5/FARO_S4_W05_A3_A3A1C4J2S1_SQL16_ACTIVATION_RECOVERY_MASTER_B1_B5_20261129.md, S1 global B5 NO-GO.
2. S1A B1–B5 original blob 7a1f06b172fc5256b01d4c4268da802bacf5d508 reauditoría de replay fence blob 4529717b3dc9b7c418a71769cbc5c71dd45e99e0 con guard 46330530796 SUCCESS; permiso inicial exact3 en parent adb2c545c5b4dacddf85021768435c3e5f3099b con guard46330628000 SUCCESS.
3. Primera implementación SHA 989d70897141a973a50261fe6f17422fb3a7319b (tres rutas) guard46330800525 SUCCESS; CI46330800609 FAILED compiler NO_COMPANION_OBJECT: línea inútil de test enum tipo como expresión, SIN XML JVM válido. B7 RED_FIX1 documentado y verificado en docs/v5/FARO_S4_W05_A3_A3A1C4J2S1A_B7_RED_FIX1_KOTLIN_ENUM_20261129.md blob 26d7fe64fb595152c7c551f38128018173a202cc. No ocultar esta incidencia ni afirmar PASS del intento inicial.
4. Permiso RED_FIX1 READY exact2 test y workflow publicado en parent f73fa044b6401296d107d430acf0da35bc4caecb; guard del parent 46331328056 SUCCESS, registro RED_FIX del código anterior y B1–B5 exactos.
5. Código de reparación SHA a8ff520fbebe3d716401e83600ebad20030c4915, FARO-UNIT:S4_W05_A3A1C4J2S1A_SQL16_FULL_POINTER_RECOVERY_POLICY_DEV, exactamente dos rutas modificadas: Sql16FullPointerRecoveryPolicyDevTest.kt (eliminó línea sin uso) y .github/workflows/faro-v5-s4-w05-a3a1c4j2s1a-full-pointer-recovery.yml (preflight exact2). **El clasificador productivo/puro Sql16FullPointerRecoveryPolicyDev.kt no se modificó**. compare_commits comprobado: 2 rutas, 1 cambio en test y 7 en workflow.
6. Guardia obligatoria del código SHA a8ff520fbebe3d716401e83600ebad20030c4915: run **46331469302**, COMPLETED SUCCESS.
7. CI dirigida **46331469346**, job **141562034874**, SHA a8ff520fbebe3d716401e83600ebad20030c4915, COMPLETED SUCCESS; parent preflight y Android SDK preparatorio PASS. Gradle **BUILD SUCCESSFUL in 1m 19s**.
8. Paso **Verify ORIGINAL JUnit XML exact suites** SUCCESS; el log original muestra:
   - Sql16FullPointerRecoveryPolicyDevTest: 40 tests, 0 failures, 0 errors, 0 skipped, casos únicos.
   - Sql16PreSwitchPhasePolicyDevTest: 16 tests, 0 failures, 0 errors, 0 skipped, casos únicos.
   - **TOTAL 56/56 PASS**; XML reales parseados en Actions, no inferidos únicamente del estado verde. ZIP no reparsado externamente.
9. Artifact XML original ID **15338361309**, w05-a3a1c4j2s1a-full-pointer-original-xml, conservado y sin expiración al verificar.

### Resultado exacto

S1A produce sólo decisiones tipadas informativas de PRE, POST, fence instalado antes de escritura aceptada, target accepted writes NO_ROLLBACK, rollback aún en SQL16 target N+1 o ya en SQL15 source N+2. Compara operationId, tipo RESTORE, full pointer ID+sequence y phases; rechaza ABA, source/target extranjeros, overflow, estados no aceptados y contradicciones entre fence/accepted. No lee/escribe SQLite, no llama a compareAndSet, no modifica BootstrapJournal ni instala replay fence, no es GenerationPreSwitchAdmissionPort ni autorización para operaciones futuras.

**B7 PASS SCOPED DEV para S1A.** Consumir permiso READY -> BLOCKED; last_code_review PASS exacto contra SHA a8ff520fbebe3d716401e83600ebad20030c4915; publicar continuidad para S1B B1–B5 de CAS full-pointer bajo owner/root lease real con guard independiente; liberar writer tras checkpoint, verificar guard documental final. S1B-E/A3 global siguen NO-GO; no repetir S1A 56/56 ni S0 anteriores.
