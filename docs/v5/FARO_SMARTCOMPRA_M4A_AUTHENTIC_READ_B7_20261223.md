# SmartCompra M4A — B7 PASS acotado DEV
Fuente ee3db66263effb96977325c824986bbc4f2ea7dc, tree 35aef51a02b88730bb10946ed1838075e5be8125. READY 1ecbed2349149bb66bb50d5ec7711dcfe603caf2, guardia 51237705102 SUCCESS. WAIT a537e904ff45f8483e3f78ac259d75c340daa073, guardia 51238787237 SUCCESS. Guardia fuente 51238634516 SUCCESS.

## B7
CI dirigida [51238634537](https://github.com/etacsantafe-source/FARO-V5/actions/runs/51238634537), cinco jobs SUCCESS, intento 1. Descargados seis ZIP originales, digest SHA-256 coincide con catálogo GitHub y CRC íntegro. Manifiesto de build verificado, APK de aplicación y androidTest dentro del tar original, ambos identificados por SHA-256 antes y después de cada uno de los nueve casos (expected/local/device/pull, PASS). Paquete ar.com.faro.alpha.productfirstdev, versionCode 66, versionName 5.0.0-dev-productfirstdev; Android API35, modo avión 1, wifi 0, sin permiso INTERNET. Nueve XML originales por phase, no duplicados agregados; cero failures/errors/skipped. 29 PNG originales 1080x2340 con hashes validados; inspección visual portada, lista y stock de a01 100% ambos temas. Inventario arroz 7 disponible/3 pendiente y porotos 3 disponible/2 pendiente; plan 6 porotos, faltan 3 hoy/1 tras recibir. Separación entre cantidad pendiente y recepción ejecutada. Pruebas efectivas:
```
cocina-1.0 a01 a01OwnGestureVerifiedStockAndPlanThemes e927b3b711ed96d03cbe782687090f550447d8e953b047873da450e006ad6bd5
cocina-1.0 a02 a02RevokeNavigateRecreateExpireAndFreshGesture 48eff6ccb47e3a9444d5d64a834ea0a0d5e639ceb1a69ef04ef798ba1f43011d
cocina-1.0 a03 a03AlteredReceiptDeniedWithoutReenrollment 6860147998a0fa41bc9fbfc0684e334de3ab9e6723e5dbd3eae01d7524071836
cocina-1.0 a04 a04MissingPortNoData 7183ca7b10e4568e1662eb3552bb0e3a196a7ac0d9c6b70c7b104761b99fc31c
cocina-2.0 a01 a01OwnGestureVerifiedStockAndPlanThemes 94b8e0873cb50b5c8f35f6d6d6ff8730f42fbacdbe41075d120173d39713b1e1
cocina-1.0 s01 s01OrdinaryHostUnknownAndNavigation 35fbf09194783e4401ecff0ab8f01f81d4d3c7a7fb0a031305732f9041d230bb
cocina-1.0 s02 s02ExplicitPreviewAndDetails a457586050de3761bece808b9dc88ea166e6e179519a7b6fa06e0e1b7278841f
cocina-1.0 s03 s03IncompletePreviewFailsClosed cc4939347edece6672a29fa31a615d8bcea4d036cb1b35b8d02907adba1d537f
cocina-1.0 h01 h01ReadDestinationFreshGestureAndRevocationThemes 6aec022d7dd727782334bd080a8b4550d6b8360dd664e24f2d9b11b60af62ae4
PASS 9 XML, 29 PNG, apk pair [['3df41db040dfa1e858410d6bbe8f5a9e1ac4dc16ac7f1cf93206f1e62bcf725b', 'v5/app/build/outputs/apk/productFirstDev/app-productFirstDev.apk'], ['9855d29c728f7cd657bd49b5fd06e4c3a35dca9d5fac535d4ebd41c777632940', 'v5/app/build/outputs/apk/androidTest/productFirstDev/app-productFirstDev-androidTest.apk']]
```
Artefactos (ID y digest):
- 17624945472 faro-smartcompra-m4a-connected-regression-originals-1.0-1: sha256:5cf2f3002248b0fefa52193bc48a246d875ebb729c7c4666c7e5dc3381e2ad3b
- 17624031778 faro-smartcompra-m4a-connected-read-originals-2.0-1: sha256:41a85c2c0d1103c7fbe9219cbee0ab30ed4b25d15144b80debdd95d521e8eff8
- 17623329511 faro-smartcompra-m4a-connected-read-originals-1.0-1: sha256:5ca10bf412678eb1060804815b9361a9b2e64b603ffddd0f0b195fb277fbbf72
- 17623017944 faro-smartcompra-m4a-build-originals-1: sha256:f5f643c565dfbb05094fc24b9ed6faa24eeb806c16b9c259516c5f3b6ddbe2cb
- 17622589383 faro-smartcompra-m4a-connected-handoff-originals-1.0-1: sha256:a78fa693751703a34c8d5ec285802fb04ec1697f61e9c55a7eadcea11da4587c
- 17622314354 faro-smartcompra-m4a-positive-51238634537-1-ee3db66263effb96977325c824986bbc4f2ea7dc: sha256:5f36486ed30921d845160ddcf1e7ef1e0523c2ea65cc8b8cc10b8a818f88ca9d

B7 PASS únicamente M4A exact7: lectura SQL16 DEV autenticada, gesto independiente, revocación/expiry/recreación, rechazo de receipt alterado sin reenrollment, puerto ausente sin datos (no implica APK sin asset), regresión M3 y handoff Cocina. No compra, Apply, precio, receipt comercial, Undo ni stock real nuevos; no M4B/C ni M5/M6 de SmartCompra. No prueba física. No repetir. Permiso consumido BLOCKED. Writer release previsto 4593 tras checkpoint, comprobar remote y guardia final. Siguiente: SmartCompra M4A B7 PASS Scoped DEV 9/9; M4B READ_ONLY: compras/recepciones, Review, Apply, recibos y Undo sobre contratos SQL16 auténticos, raíz de escritura sintética independiente. Preauditar delta y autorizar rutas exactas; Inicio/Finanzas/Cocina congelados.
