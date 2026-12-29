# F4B receipt scope RED_FIX · B6 WAIT CI
Source f8e186e771fa458f3e29d35616823d5d35691d25, tree 2c9dec5009699f7cd4055901c33af91c6590a4cc. READY 612be09af8c2a3a4e22c7385899569d03a1884fe, original preflight guard 52602808946 SUCCESS (FARO_PROTOCOL_PREFLIGHT_PASS S4_PRIVATE_ALPHA_F4B_GROUPED_PROTECTION 612be09af8c2a3a4e22c7385899569d03a1884fe). Preaudit 078455f7b2fe07fe72cfad0ccd0ebd913069682d guard52602493700 SUCCESS. Exact3, source and all three Git blobs verified against locally generated hashes.

## B6
- v5/store/reality/src/main/kotlin/ar/com/faro/v5/store/reality/RealityStore.kt bc3b1c8cb17ddeb2cd44c6e81ecaac72f0623378
- v5/app/src/privateAlphaAndroidTest/kotlin/ar/com/faro/v5/app/FaroV5PrivateAlphaProtectionApi35Test.kt a3d0dbad95a73a3c149a09e1e479b2cd90817dd1
- .github/workflows/faro-v5-private-alpha-f4b-protection-directed.yml 27e25c103f7040dda673e350fd43649a672ba817
Local static proof: receipt finalizer includes exactProtection=true and same gate owner/promotion checks; RealityStore diff only this one flag. Four complete native test bodies unmodified byte-for-byte, diagnostics fail-fast after worker idle; Python YAML parse and bash syntax PASS. Scoped timeout ceilings updated, no assertions removed. Android compile/native proof pending; not claiming local Android execution.

Directed CI 52603201918; code guard 52603198577. Other automatic historical path workflows are not manually re-run. Original failure 52598000158 / artifact18179222497 preserved. Confirm actual exact native originals (four methods, all 7 ops) and guards before B7. No APK release; 19/29. Writer released; READY consumed/BLOCKED.
