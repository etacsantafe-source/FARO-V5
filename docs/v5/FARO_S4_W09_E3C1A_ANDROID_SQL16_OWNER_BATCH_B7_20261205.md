# W09 E3C1A · Compatibilidad SQL16 multi-owner en Android DEV · B7 TEST_ONLY

## B7 — Evidencia original
SHA inicial 786dd7da0f8a7ed6a2edb3218887695d7c83ab3e; primer test Android 47500042047 rechazó un nombre de carpeta fuera del namespace protegido antes de abrir root. Corrección exact1 test-only b38528365d2c6975c86ad4903a25489639aa2d04 sin tocar el runtime. Guardia READY 47500871727 SUCCESS y guardia código 47500999032 SUCCESS; writer RELEASED 3302 antes de CI.

CI original 47500999062 SUCCESS exact SHA, API35 fuente 200%. Original 15924119657 rehasheado: ZIP 450b4eb7f43c64674b19412cea594525aa0916923ea9673dc9fc6d9de9420444; XML e440c9295cc0701066b4fe48d2741a7ea4ae89a2095f665a12ad4aa9400da226; 1/1 ownerBatchUsesPrivateSql16AndSeparatesBothReadDecisions, 0 fail/error/skips. Badging: ar.com.faro.alpha.v2coredev, launcher único, no INTERNET/ACCESS_NETWORK_STATE/POST_NOTIFICATIONS/SCHEDULE_EXACT_ALARM/RECEIVE_BOOT_COMPLETED. Hash APK reportada 617fcb3f68638c0c8317ea911cb6b2c3cf4687ff15625dc, APK no incluida en este ZIP ni rehasheada externamente.

Proceso real Android API35 con UID técnico comprobado, carpeta privada, JNI no-replace y cutover sólo del fixture DEV. La lectura utiliza la misma raíz SQL16 verificada y obtiene saldo real/estimado Finance y el producto/need seleccionado de Evidence2. Negar comercial no afecta Finance y negar Finance no afecta comercial. Los hashes de los cinco stores y el puntero quedan iguales después de leer. Se verifican grants sintéticos de test y compatibilidad técnica, no una autorización humana, modo launcher ni UI final. Sin prueba física Moto G15 ni TalkBack hablado.

B7 PASS_SCOPED_DEV_TEST_ONLY_1_1. W09 no cierra: próximo E3C1B decisiones nativas exactas del host de lectura, puente/montaje posterior bajo su permiso propio. W10/W11, H4 y efectos productivos intactos.
