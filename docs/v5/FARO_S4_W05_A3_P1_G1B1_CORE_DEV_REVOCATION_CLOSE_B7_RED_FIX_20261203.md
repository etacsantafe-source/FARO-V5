# FARO V5 · Core DEV revocation · B7 RED_FIX
## B7 — RED_FIX de selección CI
B6 `eebbacecd68d0052c298031cb93933d95bae1715`, guard 47063520853 SUCCESS. CI 47063521101 job 144104606771: Gradle pasó 13 métodos (incluidos dos nuevos), falló check esperaba 15. Original 15698812733, ZIP SHA `c4936660608af3d956a05600cf2ad06b7a3e8a0223e4bf33872cdce2c47840db`, XML SHA `34f7c3a95cf89e030cfb0a31da37b37ad20fa5d3a2361d58c30a59ca592ef667`, 13/13 y cero fallos/errores/skip. Host JVM de mismo SHA 47063521012 job 144104606788 SUCCESS, original 15698856561, ZIP SHA `544b970e78d0f98986d9eef34e418e7434838bf24b1f59e48a94ccf2959a0e72`, XML SHA `a6746d814c80fbd2afdc2d5f0f0f30031d094ad88eb98d34a66ad4699e5c3c8a` 8/8. No certificar hasta los dos métodos omitidos.
## B1
Los dos casos de proceso competidor e identidad están en FaroV5CoreDevRootLeaseCharacterizationTest, segunda clase del mismo .kt, no en FaroV5V2CoreDevRootLeaseTest. El filtro actual no alcanzó esa clase.
## B2
Reutilizar la selección dirigida ya demostrada en el B7 anterior del selector. No modificar código ni repetir los 21 PASS originales.
## B3
Apuntar sólo a la clase de caracterización y exigir ambos nombres, XML original y 2/2.
## B4 — Exact1
- `.github/workflows/faro-v5-p1-g1b1-core-dev-revocation-close.yml`
## B5
GO condicional después de guard y READY independiente, misma unidad, sin cambios de producción ni guardias del producto.
