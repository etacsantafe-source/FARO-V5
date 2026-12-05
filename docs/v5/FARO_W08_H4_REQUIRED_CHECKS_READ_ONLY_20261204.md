# H4 · Required status sin bloquear el writer · READ_ONLY

Comprobado al inicio de W08: trabajo y writer protected=false; en la rama de trabajo la lista efectiva de reglas estaba vacía. Check real en d793d889216cd2dfa413246b67ee2d763b4f5e5f: `seven-block-evidence`, GitHub Actions (app ID observado 15368). No se verificó rol admin con escritura, no se activó ninguna regla.

1. Recomendación: regla de PR + status requerido de fuente fija sobre una rama de integración separada, no main ni writer. Antes debe existir un workflow de guardia confiable para PR y, si se usa cola, merge_group; verificar el SHA que GitHub exige en cada evento. El writer conserva su flujo directo en la rama DEV.
2. Para protección futura de la rama DEV directa, probar en canary con el mismo actor real del CAS y sin bypass administrativo: crear candidato exacto en ref de prueba, confiar el check a un workflow protegido. Confirmar que el mismo SHA con rojo/ausente es rechazado, verde es autorizado; confirmar non-force y rechazo por HEAD cambiado. Liberar el lock mientras corre CI; reacquirir contra HEAD vigente antes de avanzar work al SHA validado. Resolver permisos del emisor y la fuente esperada antes de aplicar.
3. Si no se puede adjuntar de forma confiable un check antes de mover el SHA, conservar regla sólo en integración: el workflow push-only actual no puede certificar un commit aún no publicado. No exigir check en el ref writer. Registrar rollback probado antes de activación administrativa.

Fuentes: https://docs.github.com/en/repositories/configuring-branches-and-merges-in-your-repository/managing-rulesets/available-rules-for-rulesets ; https://docs.github.com/en/pull-requests/how-tos/merge-and-close-pull-requests/troubleshooting-required-status-checks .
