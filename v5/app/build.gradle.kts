plugins {
    id("com.android.application")
}

val p5PhysicalApplicationId =
    providers.gradleProperty("faroP5PhysicalApplicationId").orNull
val p5PhysicalVersionCode =
    providers.gradleProperty("faroP5PhysicalVersionCode").orNull?.toInt()
val p5PhysicalVersionName =
    providers.gradleProperty("faroP5PhysicalVersionName").orNull
val p6PhysicalApplicationId =
    providers.gradleProperty("faroP6PhysicalApplicationId").orNull
val s0PhysicalApplicationId =
    providers.gradleProperty("faroS0PhysicalApplicationId").orNull
val s1A5PhysicalApplicationId =
    providers.gradleProperty("faroS1A5PhysicalApplicationId").orNull
val s1A6PhysicalApplicationId =
    providers.gradleProperty("faroS1A6PhysicalApplicationId").orNull
val w11G15Companion = providers.gradleProperty("faroW11G15Companion").orNull == "true"

val privateAlphaAndroidTest = providers.gradleProperty("faroPrivateAlphaAndroidTest").orNull == "true"
val privateAlphaStableSigning = providers.gradleProperty("faroPrivateAlphaStableSigning").orNull == "true"
val privateAlphaVersionCode = providers.gradleProperty("faroPrivateAlphaVersionCode").orNull?.toInt()
val privateAlphaVersionName = providers.gradleProperty("faroPrivateAlphaVersionName").orNull
check((privateAlphaVersionCode == null) == (privateAlphaVersionName == null))
if (privateAlphaVersionCode != null) {
    check(privateAlphaVersionCode >= 67 && privateAlphaVersionName!!.matches(Regex("[0-9A-Za-z._-]{1,64}")))
}
if (privateAlphaStableSigning) {
    check(privateAlphaVersionCode != null && !w11G15Companion &&
        listOfNotNull(p5PhysicalApplicationId, p5PhysicalVersionCode, p5PhysicalVersionName,
            p6PhysicalApplicationId, s0PhysicalApplicationId, s1A5PhysicalApplicationId,
            s1A6PhysicalApplicationId).isEmpty())
    listOf("FARO_ALPHA_KEYSTORE_FILE", "FARO_ALPHA_KEYSTORE_PASSWORD", "FARO_ALPHA_KEY_ALIAS",
        "FARO_ALPHA_KEY_PASSWORD").forEach { check(!System.getenv(it).isNullOrBlank()) { "Missing private alpha signing input" } }
}
if (privateAlphaAndroidTest) {
    check(!w11G15Companion && listOf("faroProductFirstG0AndroidTest", "faroG5AndroidTestV2CoreDev",
        "faroX03AndroidTest", "faroS3IntegratedAndroidTest", "faroW01AndroidTest", "faroW02AndroidTest",
        "faroW03AndroidTest", "faroW04AndroidTest", "faroW05AndroidTest").none {
        providers.gradleProperty(it).orNull == "true"
    } && listOfNotNull(p5PhysicalApplicationId, p5PhysicalVersionCode, p5PhysicalVersionName,
        p6PhysicalApplicationId, s0PhysicalApplicationId, s1A5PhysicalApplicationId,
        s1A6PhysicalApplicationId).isEmpty()) { "Private alpha instrumentation must be isolated" }
}
val productFirstG0AndroidTest = providers.gradleProperty("faroProductFirstG0AndroidTest").orNull == "true"
if (productFirstG0AndroidTest) {
    val otherTestFlags = listOf(
        "faroG5AndroidTestV2CoreDev", "faroX03AndroidTest", "faroS3IntegratedAndroidTest",
        "faroW01AndroidTest", "faroW02AndroidTest", "faroW03AndroidTest",
        "faroW04AndroidTest", "faroW05AndroidTest"
    )
    check(!w11G15Companion && otherTestFlags.none { providers.gradleProperty(it).orNull == "true" } &&
        listOfNotNull(p5PhysicalApplicationId, p6PhysicalApplicationId, s0PhysicalApplicationId,
            s1A5PhysicalApplicationId, s1A6PhysicalApplicationId).isEmpty()) {
        "G0 Product First tests cannot share a legacy Android acceptance lane or physical target"
    }
}
if (w11G15Companion) {
    check(listOfNotNull(p5PhysicalApplicationId, p5PhysicalVersionCode, p5PhysicalVersionName,
        p6PhysicalApplicationId, s0PhysicalApplicationId, s1A5PhysicalApplicationId,
        s1A6PhysicalApplicationId).isEmpty()) {
        "The W11 synthetic companion cannot inherit another package or version override"
    }
    check(listOf("faroG5AndroidTestV2CoreDev", "faroX03AndroidTest", "faroS3IntegratedAndroidTest",
        "faroW01AndroidTest", "faroW02AndroidTest", "faroW03AndroidTest", "faroW04AndroidTest")
        .none { providers.gradleProperty(it).orNull == "true" }) {
        "The W11 companion cannot share a different Android acceptance lane"
    }
}

android {
    namespace = "ar.com.faro.v5.app"
    compileSdk = 37

    if (privateAlphaAndroidTest) {
        testBuildType = "privateAlpha"
        sourceSets.getByName("androidTest").setRoot("src/privateAlphaAndroidTest")
    }
    // Product First G0: dedicated sandboxed Android test lane; never compile legacy androidTest.
    if (productFirstG0AndroidTest) {
        testBuildType = "productFirstDev"
        sourceSets.getByName("androidTest").setRoot("src/productFirstG0AndroidTest")
    }

    // Explicit G5 Android CI only: instrumentation must target the isolated DEV
    // build type, never the ordinary debug/shipping application. Without this
    // opt-in property all historical test variants retain their defaults.
    if (providers.gradleProperty("faroG5AndroidTestV2CoreDev").orNull == "true") {
        testBuildType = "v2CoreDev"
        // The shared src/androidTest suite targets the historical debug app.
        // A V2-isolated G5 instrumentation build must never compile those sources.
        sourceSets.getByName("androidTest").setRoot("src/g5AndroidTest")
    }

    // Explicit test opt-in selects only the new package's two delta tests.
    if (providers.gradleProperty("faroX03AndroidTest").orNull == "true") {
        check(providers.gradleProperty("faroG5AndroidTestV2CoreDev").orNull != "true" &&
            listOfNotNull(p5PhysicalApplicationId, p6PhysicalApplicationId,
                s0PhysicalApplicationId, s1A5PhysicalApplicationId,
                s1A6PhysicalApplicationId).isEmpty()) {
            "X03 tests cannot combine G5 or historical physical application IDs"
        }
        testBuildType = "x03AiDev"
        sourceSets.getByName("androidTest").setRoot("src/x03AndroidTest")
    }

    if (providers.gradleProperty("faroS3IntegratedAndroidTest").orNull == "true") {
        check(providers.gradleProperty("faroG5AndroidTestV2CoreDev").orNull != "true" &&
            providers.gradleProperty("faroX03AndroidTest").orNull != "true" &&
            listOfNotNull(p5PhysicalApplicationId, p6PhysicalApplicationId, s0PhysicalApplicationId,
                s1A5PhysicalApplicationId, s1A6PhysicalApplicationId).isEmpty())
        testBuildType = "s3IntegratedDev"
        sourceSets.getByName("androidTest").setRoot("src/s3IntegratedAndroidTest")
    }

    // W01 D1A synthetic private ContentResolver transport instrumentation ONLY.
    // This switch never changes the default test variant or shipping products.
    if (providers.gradleProperty("faroW01AndroidTest").orNull == "true") {
        check(providers.gradleProperty("faroG5AndroidTestV2CoreDev").orNull != "true" &&
            providers.gradleProperty("faroX03AndroidTest").orNull != "true" &&
            providers.gradleProperty("faroS3IntegratedAndroidTest").orNull != "true" &&
            listOfNotNull(p5PhysicalApplicationId, p6PhysicalApplicationId,
                s0PhysicalApplicationId, s1A5PhysicalApplicationId,
                s1A6PhysicalApplicationId).isEmpty()) {
            "W01 two-PID tests require exclusive isolated W01 DEV build"
        }
        testBuildType = "w01FinanceDev"
        sourceSets.getByName("androidTest").setRoot("src/w01AndroidTest")
    }

    if (providers.gradleProperty("faroW02AndroidTest").orNull == "true") {
        val others = listOf("faroG5AndroidTestV2CoreDev", "faroX03AndroidTest",
            "faroS3IntegratedAndroidTest", "faroW01AndroidTest")
        check(others.none { providers.gradleProperty(it).orNull == "true" })
        check(listOfNotNull(p5PhysicalApplicationId, p6PhysicalApplicationId, s0PhysicalApplicationId,
            s1A5PhysicalApplicationId, s1A6PhysicalApplicationId).isEmpty())
        testBuildType = "w02ObjectivesDev"
        sourceSets.getByName("androidTest").setRoot("src/w02AndroidTest")
    }

    // W03-G emulator-only instrumentation. Never compiles the legacy androidTest suite.
    if (providers.gradleProperty("faroW03AndroidTest").orNull == "true") {
        val otherTests = listOf("faroG5AndroidTestV2CoreDev", "faroX03AndroidTest",
            "faroS3IntegratedAndroidTest", "faroW01AndroidTest", "faroW02AndroidTest")
        check(otherTests.none { providers.gradleProperty(it).orNull == "true" })
        check(listOfNotNull(p5PhysicalApplicationId, p6PhysicalApplicationId, s0PhysicalApplicationId,
            s1A5PhysicalApplicationId, s1A6PhysicalApplicationId).isEmpty())
        testBuildType = "w03MattersDev"
        sourceSets.getByName("androidTest").setRoot("src/w03AndroidTest")
    }

    if (providers.gradleProperty("faroW05AndroidTest").orNull == "true") {
        val otherTests = listOf("faroG5AndroidTestV2CoreDev", "faroX03AndroidTest",
            "faroS3IntegratedAndroidTest", "faroW01AndroidTest", "faroW02AndroidTest",
            "faroW03AndroidTest", "faroW04AndroidTest")
        check(otherTests.none { providers.gradleProperty(it).orNull == "true" })
        check(listOfNotNull(p5PhysicalApplicationId, p6PhysicalApplicationId, s0PhysicalApplicationId,
            s1A5PhysicalApplicationId, s1A6PhysicalApplicationId).isEmpty())
        testBuildType = "v2CoreDev"
        sourceSets.getByName("androidTest").setRoot("src/w05AndroidTest")
        // The delivery case needs the exact companion package and APK digest.
        // Keep it out of unfiltered tests of the original DEV installation.
        if (w11G15Companion) {
            sourceSets.getByName("androidTest").kotlin.srcDir("src/w11CompanionAndroidTest/kotlin")
        }
    }

    // W04-E native review renderer only; never changes existing Android test source sets.
    if (providers.gradleProperty("faroW04AndroidTest").orNull == "true") {
        val otherTests = listOf("faroG5AndroidTestV2CoreDev", "faroX03AndroidTest",
            "faroS3IntegratedAndroidTest", "faroW01AndroidTest", "faroW02AndroidTest",
            "faroW03AndroidTest")
        check(otherTests.none { providers.gradleProperty(it).orNull == "true" })
        check(listOfNotNull(p5PhysicalApplicationId, p6PhysicalApplicationId,
            s0PhysicalApplicationId, s1A5PhysicalApplicationId,
            s1A6PhysicalApplicationId).isEmpty())
        testBuildType = "w04CommercialDev"
        sourceSets.getByName("androidTest").setRoot("src/w04AndroidTest")
    }

    defaultConfig {
        applicationId = "ar.com.faro.alpha"
        if (listOfNotNull(
                p5PhysicalApplicationId,
                p6PhysicalApplicationId,
                s0PhysicalApplicationId,
                s1A5PhysicalApplicationId,
                s1A6PhysicalApplicationId
            ).size > 1) {
            error("P5, P6, S0, S1.A5 and S1.A6 physical application IDs are mutually exclusive")
        }
        if (p5PhysicalApplicationId != null) {
            applicationId = p5PhysicalApplicationId
        }
        if (p6PhysicalApplicationId != null) {
            applicationId = p6PhysicalApplicationId
        }
        manifestPlaceholders["faroAppLabel"] = "@string/app_name"
        if (s0PhysicalApplicationId != null) {
            applicationId = s0PhysicalApplicationId
            manifestPlaceholders["faroAppLabel"] = "FARO S0 TEST"
        }
        if (s1A5PhysicalApplicationId != null) {
            applicationId = s1A5PhysicalApplicationId
            manifestPlaceholders["faroAppLabel"] = "FARO S1 A5 TEST"
        }
        if (s1A6PhysicalApplicationId != null) {
            applicationId = s1A6PhysicalApplicationId
            manifestPlaceholders["faroAppLabel"] = "FARO S1 A6 TEST"
        }
        minSdk = 29
        targetSdk = 36
        versionCode = 66
        if (p5PhysicalVersionCode != null) {
            versionCode = p5PhysicalVersionCode
        }
        versionName = "5.0.0-dev"
        if (p5PhysicalVersionName != null) {
            versionName = p5PhysicalVersionName
        }
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    buildTypes {
        debug {
            applicationIdSuffix = ".v5dev"
            versionNameSuffix = "-debug"
        }
    }

    // Isolated offline-only V2 development build. No productive V2 activation.
    buildTypes.create("v2CoreDev") {
        initWith(buildTypes.getByName("debug"))
        applicationIdSuffix = if (w11G15Companion) ".w11g15dev" else ".v2coredev"
        versionNameSuffix = if (w11G15Companion) "-w11g15dev" else "-v2coredev"
        matchingFallbacks += listOf("debug")
        manifestPlaceholders["faroAppLabel"] = if (w11G15Companion) "FARO W11 DEV" else "FARO V2 CORE DEV"
    }

    // Chat-first isolated DEV product surface. No G15/W11, no productive activation.
    buildTypes.create("productFirstDev") {
        initWith(buildTypes.getByName("v2CoreDev"))
        applicationIdSuffix = ".productfirstdev"
        versionNameSuffix = "-productfirstdev"
        matchingFallbacks += listOf("v2CoreDev", "debug")
        manifestPlaceholders["faroAppLabel"] = "FARO Producto DEV"
    }
    // Reuse audited local Workspace/lease runtime without inheriting the technical launcher manifest.
    sourceSets.getByName("productFirstDev").kotlin.srcDir("src/v2CoreDev/kotlin")
    if (privateAlphaStableSigning) {
        signingConfigs.create("privateAlphaStable") {
            storeFile = file(requireNotNull(System.getenv("FARO_ALPHA_KEYSTORE_FILE")))
            storePassword = requireNotNull(System.getenv("FARO_ALPHA_KEYSTORE_PASSWORD"))
            keyAlias = requireNotNull(System.getenv("FARO_ALPHA_KEY_ALIAS"))
            keyPassword = requireNotNull(System.getenv("FARO_ALPHA_KEY_PASSWORD"))
            storeType = "PKCS12"
        }
    }
    // Actual privateAlpha signing requires the explicit stable key; test-only fallback is never a release.
    buildTypes.create("privateAlpha") {
        initWith(buildTypes.getByName("release"))
        isDebuggable = false
        applicationIdSuffix = ".productbeta"
        versionNameSuffix = "-alpha"
        matchingFallbacks += listOf("release", "debug")
        manifestPlaceholders["faroAppLabel"] = "FARO Alfa"
        signingConfig = when {
            privateAlphaStableSigning -> signingConfigs.getByName("privateAlphaStable")
            privateAlphaAndroidTest -> signingConfigs.getByName("debug")
            else -> null
        }
    }
    // Source only, not the DEV manifest/assets.
    sourceSets.getByName("privateAlpha").kotlin.srcDirs("src/productFirstDev/kotlin", "src/v2CoreDev/kotlin")

    // RED_FIX W01: separate offline DEV package. V2 Core remains zero-provider.
    buildTypes.create("w01FinanceDev") {
        initWith(buildTypes.getByName("v2CoreDev"))
        applicationIdSuffix = ".w01financedev"
        versionNameSuffix = "-w01financedev"
        matchingFallbacks += listOf("v2CoreDev", "debug")
        manifestPlaceholders["faroAppLabel"] = "FARO W01 FINANZAS DEV"
    }
    sourceSets.getByName("w01FinanceDev").kotlin.srcDir("src/v2CoreDev/kotlin")

    buildTypes.create("w02ObjectivesDev") {
        initWith(buildTypes.getByName("v2CoreDev"))
        applicationIdSuffix = ".w02objectivesdev"
        versionNameSuffix = "-w02objectivesdev"
        matchingFallbacks += listOf("v2CoreDev", "debug")
        manifestPlaceholders["faroAppLabel"] = "FARO Objetivos DEV"
    }
    sourceSets.getByName("w02ObjectivesDev").kotlin.srcDir("src/v2CoreDev/kotlin")

    // Isolated offline W03 DEV package; never enables shipping V2.
    buildTypes.create("w03MattersDev") {
        initWith(buildTypes.getByName("v2CoreDev"))
        applicationIdSuffix = ".w03mattersdev"
        versionNameSuffix = "-w03mattersdev"
        matchingFallbacks += listOf("v2CoreDev", "debug")
        manifestPlaceholders["faroAppLabel"] = "FARO Asuntos DEV"
    }
    sourceSets.getByName("w03MattersDev").kotlin.srcDir("src/v2CoreDev/kotlin")

    // Unique isolated UID; deliberately no V2 core or real commercial host mounted.
    buildTypes.create("w04CommercialDev") {
        initWith(buildTypes.getByName("debug"))
        applicationIdSuffix = ".w04commercialdev"
        versionNameSuffix = "-w04commercialdev"
        matchingFallbacks += listOf("debug")
        manifestPlaceholders["faroAppLabel"] = "FARO SmartCompra DEV"
    }

    // A distinct UID/Keystore for X03; never replaces the S2 debug package.
    buildTypes.create("x03AiDev") {
        initWith(buildTypes.getByName("debug"))
        applicationIdSuffix = ".x03aidev"
        versionNameSuffix = "-x03aidev"
        matchingFallbacks += listOf("debug")
        manifestPlaceholders["faroAppLabel"] = "FARO S3 IA AISLADA"
    }
    // Share existing audited host implementation, never the debug manifest.
    sourceSets.getByName("x03AiDev").kotlin.srcDir("src/debug/kotlin")

    buildTypes.create("s3IntegratedDev") {
        initWith(buildTypes.getByName("debug"))
        applicationIdSuffix = ".s3integrateddev"
        versionNameSuffix = "-s3integrateddev"
        matchingFallbacks += listOf("debug")
        manifestPlaceholders["faroAppLabel"] = "FARO S3 INTEGRADA"
    }
    sourceSets.getByName("s3IntegratedDev").kotlin.srcDir("src/v2CoreDev/kotlin")

    buildFeatures {
        resValues = true
    }
}

androidComponents {
    onVariants(selector().withBuildType("privateAlpha")) { variant ->
        if (privateAlphaVersionCode != null) variant.outputs.forEach { output ->
            output.versionCode.set(privateAlphaVersionCode)
            output.versionName.set(requireNotNull(privateAlphaVersionName))
        }
    }
    beforeVariants(selector().withBuildType("privateAlpha")) { variant ->
        if (w11G15Companion || listOfNotNull(p5PhysicalApplicationId, p5PhysicalVersionCode,
                p5PhysicalVersionName, p6PhysicalApplicationId, s0PhysicalApplicationId,
                s1A5PhysicalApplicationId, s1A6PhysicalApplicationId).isNotEmpty()) {
            variant.enable = false
        }
    }
}
dependencies {
    implementation(project(":kernel:contracts"))
    implementation(project(":kernel:runtime"))
    implementation(project(":kernel:apply"))
    implementation(project(":surface"))
    implementation(project(":control"))
    implementation(project(":delivery"))
    implementation(project(":store:reality"))
    implementation(project(":evidence"))
    implementation(project(":store:auxiliary"))
    implementation(project(":platform:android"))
    implementation(project(":platform:web"))
    implementation(project(":maintenance"))
    implementation(project(":store:generation"))
    implementation(project(":workspace"))
    implementation(libs.androidx.work.runtime)
    implementation(libs.androidx.activity)
    implementation(libs.androidx.core)
    implementation(libs.androidx.core.splashscreen)
    // M1B dormant AndroidKeyStore CryptoObject host; no Activity integration.
    implementation(libs.androidx.biometric)
    // A1 RED_FIX: align the existing transitive Fragment only in the nondebug alpha.
    add("privateAlphaImplementation", "androidx.fragment:fragment:1.9.1")
    implementation(libs.okhttp)
    implementation(libs.kotlinx.serialization.json)

    androidTestImplementation(project(":control"))
    androidTestImplementation(libs.androidx.biometric)
    androidTestImplementation(libs.androidx.test.core)
    androidTestImplementation(libs.androidx.test.runner)
    androidTestImplementation(libs.androidx.test.ext.junit)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation("androidx.compose.ui:ui-test-junit4")

    testImplementation(platform(libs.junit.bom))
    testImplementation(libs.junit.jupiter)
    testRuntimeOnly(libs.junit.platform.launcher)
}

// Android host JVM tests need Linux JNI, not the Android AAR.
// Test-only substitution: production Android and T4 classpaths stay untouched.
configurations.matching { it.name.endsWith("UnitTestRuntimeClasspath") }.configureEach {
    resolutionStrategy.dependencySubstitution {
        substitute(module("androidx.sqlite:sqlite-bundled:2.7.1"))
            .using(module("androidx.sqlite:sqlite-bundled-jvm:2.7.1"))
    }
}

tasks.withType<org.gradle.api.tasks.testing.Test>().configureEach {
    useJUnitPlatform()
}
