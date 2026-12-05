# FARO V5 · H12/H13 archive · B7 RED_FIX acotado
## B7 — RED_FIX
Código `8d9525e4919acadd7ba699fe27b6f82cd4bb6cb0`, guard 47061121058 SUCCESS; CI 47061121409 job 144096587688: 40/41 PASS, una aserción histórica roja. Original 15696598750 ZIP SHA256 `e1ddc3b149c778250d269259e8e5e4fe142e5ddbed7640b0be497e8a7d66088a`, comprobado contra Actions. XML hashes:
- ClosedHousehold12DevMaintenanceTest 3 (1 fallo) `6d569d1305c623703ee802d79e01baace1af61412c53f6916bc6723f78791465`
- H12 Evidence2 cutover 9/9 `0e5e0ebe3bfc9595d6c816610dd9bfdc88a878ae72f0f6fa6b567bd3ca3290a0`; H12 V9 replay 9/9 `8adfafc5b61adb186ac3507f373bed3c5a3f6236178a370bb4b6031feb3cec0b`
- H13 Evidence2 cutover 11/11 `240af25b6e41c8ca978f056ac1ba99464a60a6e2b68b1351a83655249ecc8803`; H13 V10 replay 9/9 `9d150dce2ebd6f9494c9bf3025356f16a401f5b0ffefb38f0404520366024df5`
Pasaron los tres casos nuevos; sin errors ni skips. No B7 PASS aún.

## B1 — Causa
`blocksLiveLeaseAndPreparedApplyBeforeSelecting` espera OverlappingFileLockException en la superficie de acquire. Desde el cutover anterior `bbea4d533`, FaroV5DevCutoverLeaseFence normaliza colisión a IllegalStateException con esa causa. Los originales muestran exactamente ese wrapper y su causa. El lease no fue adquirido: la discrepancia es del fixture, no de una autorización que haya cambiado en este SHA.

## B2
Conservar contrato normalizado, excepciones de producción y autoridad. No repetir 40 métodos verificados ni ejecutar casos ya certificados innecesariamente.
## B3
La aserción exige el tipo de frontera y la causa exacta de colisión, luego conserva comprobaciones PREPARED/no cambio de puntero ni journal. Sin modificación funcional.
## B4 — Exact2
- `v5/store/generation/src/test/kotlin/ar/com/faro/v5/generation/FaroV5ClosedHousehold12DevMaintenanceTest.kt`
- `.github/workflows/faro-v5-p1-g1b1-h12h13-archive-close.yml`
CI sólo método afectado en exact2; original XML 1/1. Vincular SHA posterior con 40/41 originales.
## B5
GO condicional tras guard documental y READY exact2 para la misma unidad. No activar V2 productiva, SQL16 ACTIVE, Apply, pagos, stock real o Auto/Noche.
