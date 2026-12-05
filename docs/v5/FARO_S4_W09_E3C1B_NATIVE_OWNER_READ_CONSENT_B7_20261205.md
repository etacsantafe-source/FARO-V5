# W09 E3C1B · Decisiones nativas separadas Android DEV · B7
Scope: componente interno de consentimiento, no emite grants del store ni monta Inicio/Chat todavía.

## B7 — Evidencia original
Código d41df73bcb14ff416dccce855b5669bec21b30ce, READY exact3 79d31717b608beba33c4b6c0de5c760f38d78654 con guardia 47501823836 SUCCESS y preflight PASS. Guardia del código 47501985576 SUCCESS. Writer CAS RELEASED 3308 antes de CI.

CI 47501985863 SUCCESS en el SHA exacto, Android API35 fuente 200%. Original 15925147207: ZIP cfad80bc02e1188b4ea01e893d53c56549c8596eba81e3965920ae552a4026fa, hash independiente XML d7f41707f12dd0c1528d16f894e059832864e037d132ad1ba65cfa1257df66e8. 1/1 nativeOwnerConsentRequiresThreeScopedGesturesAndClearsOnPause, 0 failures/errors/skips. Identidad APK ar.com.faro.alpha.v2coredev, único launcher, sin INTERNET/ACCESS_NETWORK_STATE/POST_NOTIFICATIONS/SCHEDULE_EXACT_ALARM/RECEIVE_BOOT_COMPLETED; SHA APK reportado bfa7c12a0bf5f98c604d83d18deb3ef78abbe5cf77c453422b01e310334eff37, no APK adjunta en ZIP.

Test de Activity real con raíz privada SQL16 DEV: negar seq alterna, no emitir tokens antes de clic, tres objetos/gestos independientes, cuenta en moneda distinta no habilitada, cambiar un ámbito no autoriza otro, pausa elimina los tres y retomar no rearma listeners. Sin trasladar payload ni leer datos con los tokens, sin side effects productivos. No equivale a autenticación humana productiva ni W09 GLOBAL. Siguiente C1C: testigo efímero y lectura SQL16 desde IO para las mismas decisiones; W10/W11/H4 y Moto G15 permanecen pendientes.
