# W07 · Opción A · Cierre integral DEV

## B7
GLOBAL PASS DEV aislado. Código de aceptación cff7a5e924bec91e9001d4e4e962d07b4ee45448, CI 47454060364 SUCCESS, guardia código 47454060288 SUCCESS, artefacto original 15904426940. ZIP SHA-256 `a16dd709871f63af0f3e351828c2a6afe84eaafc7e87305208f3dc93dad8c511`. 25 casos dirigidos sobre el SHA real, cero fallos, errores o skips. XML SHA-256:
- TEST-ar.com.faro.v5.maintenance.Sql16DevOwnerOperationPhaseBindingT2Test.xml (19): `8c259271242f039b95193072b384cb38b8825a0882082181eccc7ee3924372a2`
- TEST-ar.com.faro.v5.store.reality.RealityW06Sql16AtomicCoreTest.xml (5): `1e22a053796773a9dcea52fa24a0e9ad1e797637f146b8aba69b8462340b6f84`
- TEST-ar.com.faro.v5.generation.FaroV5Household16V13StagedReplayTest.xml (1): `a5fec20a324910d9b40f5abee562e2addf4d610e9e42ac60f8894e31523df6f0`

Reutilizados con rutas sin cambios: A artefacto 15898992095 4/4 ZIP `c894a796cb2dbb4b0502ee6328fae90266b42d05760700b6a66f2db9f11c43f3`; D1 artefacto 15897184605 6/6 ZIP `847b719fcfcc17e5bfb06e229e60f585b0485c0e1dbaff04fe9db4498ed5c0a2`. Total 35 pruebas de alcance W07, sin contar duplicaciones por recertificación.

### Decisión de aceptación
- A: cotización neta y promociones con procedencia, moneda, medio y vigencia. C01/C04/PX01/PX04/PX05/PX17.
- B+C: una Review para los dos owners y una transacción/receipt para compra y egreso confirmado al contado; dos intakes convergen, sin stock ni efecto externo; fallback y grants ajenos denegados. C01/C05/C06/C07/C08/PX06–PX11/PX13/PX15.
- D: financiación mensual uniforme sin gasto ficticio, beneficio esperado separado y reintegro acreditado confirmado con receipt propio sin duplicar ni tocar el original; rollback/recovery. C02/C03/PX02/PX03/PX09/PX10/PX14/PX18.
- Retorno: devolución íntegra cash con dos autoridades y un solo receipt compensatorio en copia autenticada FBS2 de cinco stores, antes de stock y sin crédito previo. Origen conservado y proyección reabierta sin nuevo Apply. PX16.

Exclusiones explícitas, sin inventar permisos: múltiples cuentas/monedas, financiamiento no uniforme, retornos parciales/financiados/con crédito previo, recepción física (PX12 pertenece a W04), cambios de catálogo, pagos externos, stock real, Android y Moto G15 NOT_RUN, V2/SQL16 productivos y Auto/Noche OFF. El checkout de producción no se ejecutó ni se autorizó. Sin W08 funcional. Guardia de este checkpoint debe ser SUCCESS y writer remoto RELEASED antes de informar cierre.
