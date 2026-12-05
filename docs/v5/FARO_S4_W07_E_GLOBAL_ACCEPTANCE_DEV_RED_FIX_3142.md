# S4_W07_E_GLOBAL_ACCEPTANCE_DEV scoped repair

## B7
RED_FIX. Código ff275c7a4a065a5cfc2f83cb81abfaf507740036; CI 47453791716 FAILURE; guardia 47453791536 SUCCESS. La preflight local había validado tres rutas; workflow heredó erróneamente conteo anterior de ocho cambios para B6 regular. Las pruebas no se ejecutaron. Ajustar sólo el conteo exacto de cambios del workflow a tres; no tocar guardia, código ni autoridad.
Ruta exacta a corregir: .github/workflows/faro-v5-w07-global-acceptance.yml. No se declara PASS.
