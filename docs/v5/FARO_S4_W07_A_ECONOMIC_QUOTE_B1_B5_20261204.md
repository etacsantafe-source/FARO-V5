# W07-A · Contrato económico DEV · B1–B5 diferencial
Base `310614476dfe1b7822191541849545c26eeff987`, guardia 47439994916 SUCCESS. No READY en esta publicación.

## B1
P07 delta D05/D07/D08/D12, C01/C02/C04/C07; P08 §9 y precook W07-A gobiernan esta unidad. W06 código d17dc438f59fc8592928eba9bc2b5e2afb868e7e, CI 47430932186 y guardia 47430932344 SUCCESS, cierre 7c717d5170ed6535cc85cb8525c63cd627ce364b y endurecimiento posterior conservados. No repetir T01–T20. En HEAD, S4W04ObservedPromotionScenario se declara hipótesis histórica, no precio vigente ni elegibilidad; DeferredCommercialBenefitNotes son avisos no monetarios. Sql16DevW06CanonicalReview ya exige comercio y Finance independientes, misma moneda/importe/cuenta, revisión y fingerprint. Busca un input económico puro anterior a dicho acoplamiento, no un nuevo registro de dinero.

## B2
Mantener invariante V4.4 de revisión y recibo, rechazar doble commit (P08 §9/G0D3). Reusar distinción presupuesto/real de W04, no sus estimaciones como hechos; reusar minor units y la separación de moneda/owner de Finance y Household de W06, no tocar su schema, tests o catálogo. No se adapta aplicación ni capa durable.

## B3
Descartar sumar reintegros esperados al saldo, interpretar puntos como dinero, aceptar historial como promoción confirmada o aceptar precio y cálculo suministrados como resultante por UI. Usar contrato tipado puro en Household para precio base y términos de promo ya resueltos en minor units, con fenceline de fuente/revisión, tiempo y alcance de medio verificado por caller independiente. No hacer FX, no redondear porcentajes ni aplicar stacking del usuario en esta unidad. A+B separados: el acople real al Review necesita probar su propia identidad/términos tras validar este contrato.

## B4
Rutas exactas:
- v5/owner/household/src/main/kotlin/ar/com/faro/v5/owner/household/api/W07EconomicQuote.kt
- v5/owner/household/src/test/kotlin/ar/com/faro/v5/owner/household/api/W07EconomicQuoteTest.kt
- .github/workflows/faro-v5-w07-economic-quote.yml
Validar moneda ISO-forma y un solo código por cotización, importe base positivo, fuente no vacía, revisión, ventana [inicio,fin) y asOf explícito. Promoción inmediata y diferida conservan fuentes/ventanas separadas, montos positivos y un scope opaco de medio no credencial que debe coincidir con la evidencia proporcionada por caller confiable. La evaluación no emite autoridad ni autentica por sí sola esa evidencia. Descuento nunca supera base, reintegro no supera monto neto en perfil acotado; puntos no se aceptan como beneficio monetario. Salida conserva cada término, precio neto cotizado y reintegro condicionado aparte; no hay concepto REAL/receipt/ledger ni modo de marcar pagado. Sin stocks, apps/productivo, W06, V4.4 o activación Android.

## B5
GO para contrato puro JVM y cuatro pruebas: descuento inmediato C01 conserva fuentes y produce cotización 80000 de 100000; reintegro C02 no reduce cotización y conserva procedencia y condición; fecha de observación futura/inicio/fin de oferta y scope equivocado o ausente deniegan; cantidades inválidas/moneda cruzada/fuente ausente y valores límite fail-closed sin overflow. B6 pendiente; no declarar que cuenta, medio, monto pagado o promoción fueron autenticados, ni que W07-B–E pasaron. CI dirigida, XML originales y guardia por SHA.
