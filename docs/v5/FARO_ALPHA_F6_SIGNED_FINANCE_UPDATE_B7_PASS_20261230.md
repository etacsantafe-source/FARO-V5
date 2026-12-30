# FARO Alpha F6 — B7 PASS nativo · 2026-12-30

## B7

PASS de S4_PRIVATE_ALPHA_F6_SIGNED_FINANCE_UPDATE, fuente ffa1290d1ce55c97654e2b7980ca96101d260f9c, tree 8d7af9e2861e7d11c395cb1596531fedcfce5fa3. Autorización humana Sentinel_2d194e5d01fc8191ae7f2afafa156f88 (exact3 y publicación si verde). Guardia fuente 52833239960 SUCCESS, guardia WAIT 52833378036 SUCCESS, run Android 52833240247 intento 1, job 163547996492 SUCCESS. Todos los pasos SUCCESS. Una instancia API35, sin repetir las 29 operaciones financieras ya certificadas.

Originales descargados, SHA256 de cada ZIP cotejado contra metadatos GitHub, integridad ZIP y equivalencia exacta de todos los archivos de evidencia entre ZIP completo y candidato comprobadas:
- Escenario limpio artifact 18276325320 SHA256 825bf55a42e024f97c40547c93d2f142ab99cf5a0c4345536f9e0f8d402eb981.
- Originales completos artifact 18276822344 SHA256 19c73673740ca221f70eaf8d7e9784197c4dbad053c9b3790f30eb74ac02881d.
- Candidato artifact 18276812322 SHA256 752e8bf6f7444ba3cfa88e07f2dbc99e03396cee21634779f2c66361ad9593da. Solo contiene APK 77 y originales, sin APK donante/instrumentación/secretos de firma.

7/7 originales Android OK (1 test) en cada caso, STATUS_CODE: 0, INSTRUMENTATION_CODE: -1 y sin marcadores de fallo:
clean68-stage, clean68-installed, clean77-finance, donor76-finance, donor76-stage, donor76-installed, populated77-finance. Crash logs ambos vacíos. Resultado literal FARO_ALPHA_F6_SIGNED_FINANCE_UPDATE_NATIVE_PASS.
- 68 publicada auténtica SHA256 843d673eff6903596d5d6fcfea00649eaa8b37f92abe0c0cd320070fbca00916 → 77, activación limpia real: CLEAN_68_TO_77_AUTHENTIC_EMPTY_FINANCE.
- 76 sintética poblada → misma 77 por actualizador con consentimiento Android; tras reinicio frío, SHA canónico pre/post idéntico 2536b5b1a1b03521e228549ea452e64395f7df6ca2d840d6d822396085de9bb8. Preserva raíz, identidad, revisión, cuentas, movimientos, planes, pagos y recibos del fixture.
- Hash de APK real instalado antes/después y test APK cotejados con apk-pair-sha256.txt. Firma estable verificada en 68, 76, 77. Package ar.com.faro.alpha.productbeta, versionCode 77, APK 59db47f08a90e6e34ff1e9dc61c9070203a312f89ad514d936ca3fcb980e51d0, 62130328 bytes, certificado SHA256 341994c516d63020da91c168f1d46fabcd5f5af4d32e1275e854c6e6aa0e6282.

B7 PASS limitado al binario exacto y casos sintéticos; sin prueba física G15, datos reales, backup/restauración manual ni undo certificados. Publicación todavía NO realizada; sigue solicitud de release exact1 documental tras guardia de este checkpoint. Solo APK firmado y manifest al canal previamente aprobado, manifest último. No publicar evidencia ni secretos en release. Writer liberado.
