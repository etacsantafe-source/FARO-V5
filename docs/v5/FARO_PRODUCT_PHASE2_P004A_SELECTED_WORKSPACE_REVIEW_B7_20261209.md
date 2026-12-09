# Producto Primero · P0-04A · Review en Chat seleccionado

## B7
PASS acotado a SQLite DEV/JVM. Código `342b55f011af4b837dfe02066b03f343a1635016` exacto en tres rutas; preflight local y del checkout GitHub; guardia READY 48399662595 SUCCESS; guardia de código 48399973255 SUCCESS.

La creación y la decisión humana comprueban conversación activa, token y revisión de Workspace dentro de la transacción SQLite, antes de aplicar replay. No se admite un contexto obsoleto tras A→B→A. Los rechazos por Chat inactivo/archivado, token o fingerprint ajeno no escriben ni duplican la Review. El camino staged previo sigue funcionando. Aprobar no genera Apply, transacción ni recibo.

CI 48399973659 SUCCESS, job 148646666321. [Original](https://github.com/etacsantafe-source/FARO-V5/actions/runs/48399973659/artifacts/16332624905) 4/4 (3 nuevas + 1 regresión), cero fail, error o skip. ZIP SHA-256 `fb8cf4a1fbfeb4d85aebd7da9c52324bdc3d406efbb2c9ab0dd0804f1e1ba436`; XML SHA-256 `9904570cc88399a9b3093f4e30bfe37b14d4c992f205fb5d2ef4f7e8406f833a`.
- activeReviewPortReadsVerifiedPlanAndOnlyAcceptsHumanDecision
- selectedReviewDeniesArchivedConversationWithoutPersistingProposal
- selectedReviewRejectsOldContextAfterSwitchAndReturnAndReopens
- selectedReviewStagesOnlyOnCurrentChatAndNeverDuplicates

No se montó UI, no se ejecutó Android ni se modificó Reality o dinero. P0-04 global sigue abierto. Siguiente P0-04B READ_ONLY: adaptar el launcher al Workspace real con una propuesta explícita, y diseñar por separado la admisión de Finance en una raíz de escritura sintética. No reutilizar como autoridad la raíz de lectura ni el host W10. Para recuperación, probar identidad exacta de contexto/recibo y no reenviar Apply.
