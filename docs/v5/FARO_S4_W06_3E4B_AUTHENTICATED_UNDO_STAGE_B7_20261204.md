# W06-3E4B · Cinco stores autenticados a copia Undo v17
## B7
PASS ACOTADO 2/2, cero fallos, errores u omitidos. B6 funcional `4a624c5d848af37d530a9b3239b029bffc21b48d`, READY/preflight exact5 y guardia 47426014611 SUCCESS. El primer run 47426204552 fue rojo únicamente en el verificador de etiquetas, aunque Gradle y las dos pruebas habían terminado bien. RED_FIX 0427727afec0be25540f27e804033a036113b93d guardia 47427078010 SUCCESS; corrección exclusivamente al sufijo conocido (Path). Los otros cuatro blobs no cambiaron.
SHA verificado `89f96494c043d3ee2c99caf46960c283a0ac7e2d`, [guardia 47427288119](https://github.com/etacsantafe-source/FARO-V5/actions/runs/47427288119) SUCCESS, [CI 47427287850](https://github.com/etacsantafe-source/FARO-V5/actions/runs/47427287850) SUCCESS. [XML original](https://github.com/etacsantafe-source/FARO-V5/actions/runs/47427287850/artifacts/15891971870), ZIP SHA-256 `bf9cf06e056672b776e93a161ef4809df4807deae2b0230ab2675e7154a2c170`, XML `22d9233ae8bec5933174ac9e5fdd2c116bd497af0a3cc8aee46eb4d78d2f76cf`, ligados al SHA exacto.

- Auth restore de los cinco stores del COMMIT W06 real exportado del WAL, fuente y puntero intactos; copia privada v17, origen restaurado sigue SQL16, mismo receipt, compra y gasto, cero grants restaurados y cero efectos Undo por migrar.
- Pin de cinco inodos nuevos y READY sellado después de fsync, ligados al archive y a ambas identidades. Rechazo de ciphertext alterado, sequence incorrecta, sidecars o enlaces sin publicar/adoptar residuo. Cuatro archivos de apoyo conservan bytes del restore previo; perfil v17 aislado no activa ni cambia selección. No stock, pagos, Internet ni Android.
- Sin composición operativa ni T17 global aún. Hace falta observar el COMMITTED original en Workspace, una Review nueva, dos grants vivos y el mismo Undo verificable sobre esta etapa. W07 BLOCKED.

Siguiente delta: docs/v5/FARO_S4_W06_3E4C_AUTHENTICATED_ATOMIC_UNDO_B1_B5_20261204.md; necesita guardia y READY exacto.
