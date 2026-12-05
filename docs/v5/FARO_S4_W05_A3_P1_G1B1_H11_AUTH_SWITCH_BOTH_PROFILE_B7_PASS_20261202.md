# FARO V5 · G1B1 · cuatro owners H11 DEV
## B7 — PASS acotado JVM
- Unidad `S4_W05_A3_P1_G1B1_H11_TWO_PROFILE_CUTOVER_AUTH_AND_SWITCH_LEASE_DEV`; B1–B5 guardia 47014443371 SUCCESS, READY exact9 `40b9b5c95f501f973a3bd913e26470bb91b2ebbf` guardia 47014606437 SUCCESS, B6 `96dc0e7f6113a3ba6fff1c23aac422c13865c607` guardia 47014863578 SUCCESS, writer RELEASED 2751 ref `f10a4e320415cd106f35871c80cba80a9ae3da99`.
- CI 47014863635 SUCCESS; ZIP original `15675009131` `sha256:8fa87e3ceaae619c49c5a9658731545960ac6dac655396d460ff2d619ece23e4` descargado y verificado. **38/38** en cuatro XML originales sin fallos, errores, skips o duplicados:
  - `FaroV5Household11DevCutoverAuthorizationTest`: 9/9, SHA256 `c26ca01de2ef9fe316fc2e9cf82a72f6b4ce8c5c694f6d4c95a29373eb9e60b0`.
  - `FaroV5Household11Evidence2DevCutoverAuthorizationTest`: 9/9, SHA256 `26e8c9d07391c7e6177b3c6d13238c33bcd05136d39c643623c30ffa2ae7a109`.
  - `FaroV5Household11DevJournaledCutoverTest`: 9/9, SHA256 `259d8b04d0200bbef4729370c5625177109030916b48b74af7aeb9875fcb4cda`.
  - `FaroV5Household11Evidence2DevJournaledCutoverTest`: 11/11, SHA256 `069c28ab2a9f42069ca72f956d0e799061b665815b9c0afe76ff0e363c94a7fd`.
- Cuatro negativas nuevas y 34 regresiones. Autorizaciones legacy/Evidence2 no pueden continuar al perder identidad en ticket/journal; ambos switches conservan fences de pointer/journal/replay, sin rollback ante cierre incierto suprimido. Evento controlado tras publicación no avanza journal/writes. Lease de cada owner conserva separación de etapas y de perfiles.
- Consumir permiso. C4J2R probe STAGED aún usa canal crudo, siguiente paquete; selector común, API35 e interproceso no certificados, G2–G5 no iniciados. SQL16 ACTIVE, V2 productiva, pagos, stock real y Auto/Noche OFF.
