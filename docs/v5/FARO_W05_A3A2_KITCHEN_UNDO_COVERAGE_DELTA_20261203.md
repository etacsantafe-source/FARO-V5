# A3A2 · Delta de cobertura de Undo: PLAN y reprogramación

## B7 — RED_FIX de cobertura; todavía no certificado
Código `75fdb4a0c03b341012091823a900820f702ee4cb`, guard 47220273824 y CI 47220273946 SUCCESS. Original 15780374799, ZIP `754b4376267a8c9cca209c9252ec84cdbcaade52249bb40b29d4694f55a9edb3`, XML `f4a1d39f6f875d044ec2ce6d46ddcc26f61aa6398fcbd2ccf957c1ef05a49611`, 3/3 sin fallos. La auditoría confirmó Undo de alta/edición/baja/CANCEL y origen ajeno o envejecido, pero detectó que el test de PLAN sólo verificaba el origen stale y faltaban dos pruebas positivas que B5 exige: cancelar por Undo de un primer PLAN y restaurar el día anterior por Undo de una reprogramación. No aceptar un PASS parcial como cierre.

## Delta B5
Sin cambios de lógica ni ampliación de permisos. Ejercitar las dos trayectorias dentro de la prueba de ciclo auténtico y rechazar falsa compensación con origen mutado. Verificar revisiones, días, cancelación, conteo de recibos y cero cambios de stock. Reejecutar las tres pruebas con originales del SHA de corrección; trigger dirigido y camino exacto de test ya autorizados.
