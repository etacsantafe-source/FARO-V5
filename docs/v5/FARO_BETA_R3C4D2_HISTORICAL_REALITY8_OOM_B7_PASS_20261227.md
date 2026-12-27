# FARO V5 · R3-C4D2 histórico Reality8 OOM B7 PASS CI-only

## B6
READY 8fb5309d84343c7af9523e1b17ece984e2602631 guard 52052372605 SUCCESS; fuente 38766eaa3c1ad6b79aa86a87300b50ece25381d2 árbol fa54165b82f559c8bbd36cad1c1495f9ca4c4d4f, exact1 diff solo workflow histórico; preflight y gate local PASS. Un worker, compilador in-process, JVM 4096m + metaspace1024m; mismos selectores y validador, upload XML originals. Sin cambios de producto, guardia, triggers, ni permisos funcionales adicionales. WAIT f281865f8354aa723624feca720dd0c13b73c3e7 guard 52052743836 SUCCESS.

## B7
CI histórica 52052675724 SUCCESS job160947178537, guard 52052675722 SUCCESS. Artefacto 17952749277 SHA256 ZIP 837bcd8c8ac91a61a3edb2eddf4b368d70f3b7b8e54d6c945e40e73b3f3d2dc6, original descargado y validado; 12 host +44 kernel =56/56 PASS, cero failure/error/skipped.
- app/build/test-results/testDebugUnitTest/TEST-ar.com.faro.v5.app.FaroV5Planning8ReviewedApplyHostT2Test.xml 12 PASS SHA256 1d9469553dff9c2f916b6b89c570303184d754d1efe9752d43e9089be9c81320
- kernel/apply/build/test-results/test/TEST-ar.com.faro.v5.kernel.apply.ApplyBindingResolutionGateTest.xml 5 PASS SHA256 083d0efb318bb53b25e9a9e6100080e95c8eb1a872be9ecc1e8b5dff3a3fcb8f
- kernel/apply/build/test-results/test/TEST-ar.com.faro.v5.kernel.apply.ApplyPreflightGateTest.xml 9 PASS SHA256 36537c47d0c77f981c81f392a39e834120abacbc3aeed6ba135e6329799010ca
- kernel/apply/build/test-results/test/TEST-ar.com.faro.v5.kernel.apply.ApplyRecoveryResolverTest.xml 6 PASS SHA256 e5b28ae8299670d8b991d157ea9b9e17aac085970a0705337c43c9ff5826999a
- kernel/apply/build/test-results/test/TEST-ar.com.faro.v5.kernel.apply.ApplyRetryReceiptGateTest.xml 5 PASS SHA256 66b6526abc65d12694bbfc7ab5d3bd3ccd85794cdead036049c04b7d2ad9cc45
- kernel/apply/build/test-results/test/TEST-ar.com.faro.v5.kernel.apply.ApplyTransactionExecutorTest.xml 13 PASS SHA256 b1acdf4b26a69a5336b1508e1d12976bf24f6000d44d984faeb5eef84a0fb7c7
- kernel/apply/build/test-results/test/TEST-ar.com.faro.v5.kernel.apply.ApplyTransactionFinalCommitGateTest.xml 6 PASS SHA256 c5c3a78c9cca6d4afe146d20586949bc9c9d42676b1a0185bf3a93e22041c8b8

Rojo original 52048621096 y reintento 160939697506 conservados como evidencia OOM antes de tests. Recuperación en SHA sólo workflow; diff de v5 vacío. Los 47/47 dirigidos ya certificados en f27b8072ba2e938e5f736afcdcb3e2dd6ba6dd64 conservados sin repetir. Fanout previo 59 SUCCESS 31 SKIPPED y único rojo ahora reparado. No implica beta global. Siguiente R3-C4D3 exact8 autorizado; emitir READY separado después de guardia.
