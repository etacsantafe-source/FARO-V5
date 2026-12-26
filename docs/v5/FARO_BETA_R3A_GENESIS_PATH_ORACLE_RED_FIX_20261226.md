# FARO R3-A — RED_FIX de oráculo de prueba, delta 1 ruta

## B1
Base f3326bda152eb9ea2d1f811563cc1a7156b9f318, source 37869e88eda2d36a97af410461917a8dca7e4e2c. Direct CI 51888862792 FAILURE; guard código 51888862763 SUCCESS, checkpoint guard 51888957896 SUCCESS. Original XML artifact 17888343328 ZIP SHA256 37f391ebc1dc8ef7721901b819e071e0e32c975c2accb9a5bac8804bb27713e7, XML SHA256 29fcc27eaddc172140c84755ad1e456341bd7ab4407aa2c3f4abb2a7caf196fd: 10 tests, 2 failures, 0 errors/skips; G01–G06 G09 G10 PASS; G07 line 150 assertTrue false, G08 NoSuchFileException line 25, caller line 161. Compilation succeeded. G4 and S3 receipt regressions SUCCESS; M1/M2 still running as of check.

## B2
FileStorageGenerationLayout.directoryFor uses generation-SHA256(id); tests falsely assume raw ID folder. Product stage uses actual layout and returned path. Correct test oracle using FileStorageGenerationLayout.requireStaged(desc.generationId).directory; assert G07 injected path/retained original and selected replacement, G08 exact injected failure and preserved bytes. No production change.

## B3
Reuse actual canonical layout API and existing fault hooks; never scan folders or recreate the expected generation; preserve negative assertions and actual SQL data. No changes to storage or guard.

## B4
Actual functional delta exactly one path: v5/store/generation/src/test/kotlin/ar/com/faro/v5/generation/FaroV5BetaCleanGenesisStageTest.kt. The existing directed workflow requires parent permit length=4 and permits a nonempty exact subset of its original literal scope. Reissue same originally authorized exact4 READY to satisfy unchanged workflow, committing solely test path; no broadened scope, no new authorization. For subsequent code preflight use actual test path and original scope.

## B5
Verify both replacement variants actually injected using residue and bytes, pointer absent. G08 confirmed injected fault and original bytes retained across rejected second build. Re-run all ten directed cases unchanged except strengthened oracles; preserve original red. If another actual failure, classify without weakening. R3-B remains BLOCKED, no activation.

## B7 RED_FIX
Code compiled; eight directed original tests verified PASS; two negative-test oracles fail from wrong path. RED_FIX only this test delta. No R3-A B7 PASS yet.
