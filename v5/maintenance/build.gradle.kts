plugins {
    id("faro.jvm-library")
}

dependencies {
    implementation(libs.androidx.sqlite.bundled)
    implementation(project(":kernel:contracts"))
    implementation(project(":kernel:apply"))
    implementation(project(":kernel:runtime"))
    implementation(project(":workspace"))
    implementation(project(":store:reality"))
    implementation(project(":evidence"))
    implementation(project(":store:auxiliary"))

    testImplementation(platform(libs.junit.bom))
    testImplementation(libs.kotlinx.serialization.json)
    testImplementation(libs.junit.jupiter)
    testRuntimeOnly(libs.junit.platform.launcher)
}

// The forked crash fixture needs all main/test outputs and runtime dependencies.
tasks.withType<org.gradle.api.tasks.testing.Test>().configureEach {
    doFirst { systemProperty("faro.maintenance.test.runtimeClasspath", classpath.asPath) }
}

// Only the isolated instrumentation APK receives this sealed pre-cutover fixture.
tasks.register<JavaExec>("exportKitchenAndroidFixture") {
    dependsOn(tasks.named("testClasses"))
    classpath = sourceSets.getByName("test").runtimeClasspath
    mainClass.set("ar.com.faro.v5.maintenance.FaroSql16KitchenDevFixtureExport")
    doFirst {
        args(providers.environmentVariable("FARO_KITCHEN_ANDROID_ASSETS").get())
        providers.environmentVariable("FARO_KITCHEN_ANDROID_UID").orNull?.let { args(it) }
    }
}

tasks.register<JavaExec>("exportW06RecoveryFixture") {
    dependsOn(tasks.named("testClasses"))
    classpath = sourceSets.getByName("test").runtimeClasspath
    mainClass.set("ar.com.faro.v5.maintenance.FaroSql16W06RecoveryFixtureExport")
    doFirst {
        systemProperty("faro.maintenance.test.runtimeClasspath", classpath.asPath)
        args(providers.environmentVariable("FARO_W06_RECOVERY_FIXTURE").get())
    }
}

// Test APK only: an isolated synthetic cross-owner SQL16 fixture.
tasks.register<JavaExec>("exportW09RadarAndroidFixture") {
    dependsOn(tasks.named("testClasses"))
    classpath = sourceSets.getByName("test").runtimeClasspath
    mainClass.set("ar.com.faro.v5.maintenance.FaroSql16RadarBatchAndroidFixtureExport")
    doFirst { args(providers.environmentVariable("FARO_W09_ANDROID_ASSETS").get()) }
}

// Offline build producer; only the opt-in isolated target APK lane consumes this output.
tasks.register<JavaExec>("exportW09SyntheticDevEnrollment") {
    dependsOn(tasks.named("testClasses"))
    classpath = sourceSets.getByName("test").runtimeClasspath
    mainClass.set("ar.com.faro.v5.maintenance.FaroSql16SyntheticDevEnrollmentExport")
    doFirst { args(providers.environmentVariable("FARO_W09_SYNTHETIC_DEV_ASSETS").get()) }
}

// W10 opt-in isolated target APK only: separate synthetic Review bootstrap, no owner grant.
tasks.register<JavaExec>("exportW10ReviewSyntheticEnrollment") {
    dependsOn(tasks.named("testClasses"))
    classpath = sourceSets.getByName("test").runtimeClasspath
    mainClass.set("ar.com.faro.v5.maintenance.FaroSql16ReviewSyntheticEnrollmentExport")
    doFirst { args(providers.environmentVariable("FARO_W10_SYNTHETIC_REVIEW_ASSETS").get()) }
}

// Offline build producer for the independently identified ProductFirst DEV APK.
tasks.register<JavaExec>("exportProductObjectiveSyntheticEnrollment") {
    dependsOn(tasks.named("testClasses"))
    classpath = sourceSets.getByName("test").runtimeClasspath
    mainClass.set("ar.com.faro.v5.maintenance.FaroProductObjectiveSyntheticEnrollmentExport")
    doFirst { args(providers.environmentVariable("FARO_PRODUCT_OBJECTIVE_DEV_ASSETS").get()) }
}

// Offline producer of the distinct Finance-only image for ProductFirst DEV.
tasks.register<JavaExec>("exportProductFinanceSyntheticEnrollment") {
    dependsOn(tasks.named("testClasses"))
    classpath = sourceSets.getByName("test").runtimeClasspath
    mainClass.set("ar.com.faro.v5.maintenance.FaroProductFinanceSyntheticEnrollmentExport")
    doFirst { args(providers.environmentVariable("FARO_PRODUCT_FINANCE_DEV_ASSETS").get()) }
}


// Independent D25 read-only dashboard; never alters the P003A export.
tasks.register<JavaExec>("exportProductFinanceDashboardEnrollment") {
    dependsOn(tasks.named("testClasses"))
    classpath = sourceSets.getByName("test").runtimeClasspath
    mainClass.set("ar.com.faro.v5.maintenance.FaroProductFinanceDashboardEnrollmentExport")
    doFirst { args(providers.environmentVariable("FARO_PRODUCT_FINANCE_DEV_ASSETS").get()) }
}

// Offline build-author only: package an independent technical SQL16 seed.
tasks.register<JavaExec>("exportProductFinanceWriteEnrollment") {
    dependsOn(tasks.named("testClasses"))
    classpath = sourceSets.getByName("test").runtimeClasspath
    mainClass.set("ar.com.faro.v5.maintenance.FaroProductFinanceWriteEnrollmentExport")
    doFirst { args(providers.environmentVariable("FARO_PRODUCT_FINANCE_WRITE_DEV_ASSETS").get()) }
}

// ProductFirst Android DEV only; an independent pristine account image.
tasks.register<JavaExec>("exportProductAccountEnrollment") {
    dependsOn(tasks.named("testClasses"))
    classpath = sourceSets.getByName("test").runtimeClasspath
    mainClass.set("ar.com.faro.v5.maintenance.FaroProductAccountEnrollmentExport")
    doFirst { args(providers.environmentVariable("FARO_PRODUCT_ACCOUNT_DEV_ASSETS").get()) }
}

// Independent synthetic DEV-only expense fixture.
tasks.register<JavaExec>("exportProductExpenseEnrollment") {
    dependsOn(tasks.named("testClasses"))
    classpath = sourceSets.getByName("test").runtimeClasspath
    mainClass.set("ar.com.faro.v5.maintenance.FaroProductExpenseEnrollmentExport")
    doFirst { args(providers.environmentVariable("FARO_PRODUCT_EXPENSE_DEV_ASSETS").get()) }
}

tasks.register<JavaExec>("exportProductObjectiveWriteEnrollment") {
    dependsOn(tasks.named("testClasses"))
    classpath = sourceSets.getByName("test").runtimeClasspath
    mainClass.set("ar.com.faro.v5.maintenance.FaroProductObjectiveWriteEnrollmentExport")
    doFirst { args(providers.environmentVariable("FARO_PRODUCT_OBJECTIVE_WRITE_DEV_ASSETS").get()) }
}

// Independent synthetic DEV-only income fixture.
tasks.register<JavaExec>("exportProductMatterWriteEnrollment") {
    dependsOn(tasks.named("testClasses"))
    classpath = sourceSets.getByName("test").runtimeClasspath
    mainClass.set("ar.com.faro.v5.maintenance.FaroProductMatterWriteEnrollmentExport")
    doFirst { args(providers.environmentVariable("FARO_PRODUCT_MATTER_WRITE_DEV_ASSETS").get()) }
}

// Independent synthetic DEV-only income fixture.
tasks.register<JavaExec>("exportProductIncomeEnrollment") {
    dependsOn(tasks.named("testClasses"))
    classpath = sourceSets.getByName("test").runtimeClasspath
    mainClass.set("ar.com.faro.v5.maintenance.FaroProductIncomeEnrollmentExport")
    doFirst { args(providers.environmentVariable("FARO_PRODUCT_INCOME_DEV_ASSETS").get()) }
}

// Independent synthetic DEV-only transfer fixture.
tasks.register<JavaExec>("exportProductTransferEnrollment") {
    dependsOn(tasks.named("testClasses"))
    classpath = sourceSets.getByName("test").runtimeClasspath
    mainClass.set("ar.com.faro.v5.maintenance.FaroProductTransferEnrollmentExport")
    doFirst { args(providers.environmentVariable("FARO_PRODUCT_TRANSFER_DEV_ASSETS").get()) }
}

// Separate build-only ProductFirst Matter image; no runtime grant.
tasks.register<JavaExec>("exportProductMatterEnrollment") {
    dependsOn(tasks.named("testClasses"))
    classpath = sourceSets.getByName("test").runtimeClasspath
    mainClass.set("ar.com.faro.v5.maintenance.FaroProductMatterEnrollmentExport")
    doFirst { args(providers.environmentVariable("FARO_PRODUCT_MATTER_DEV_ASSETS").get()) }
}

// Isolated read-only fixture for exact obligation/account provenance.
tasks.register<JavaExec>("exportProductObligationEnrollment") {
    dependsOn(tasks.named("testClasses"))
    classpath = sourceSets.getByName("test").runtimeClasspath
    mainClass.set("ar.com.faro.v5.maintenance.FaroProductObligationEnrollmentExport")
    doFirst { args(providers.environmentVariable("FARO_PRODUCT_OBLIGATION_DEV_ASSETS").get()) }
}

// Separate offline synthetic Kitchen image for the opt-in ProductFirst DEV read lane.
tasks.register<JavaExec>("exportProductKitchenEnrollment") {
    dependsOn(tasks.named("testClasses"))
    classpath = sourceSets.getByName("test").runtimeClasspath
    mainClass.set("ar.com.faro.v5.maintenance.FaroProductKitchenEnrollmentExport")
    doFirst { args(providers.environmentVariable("FARO_PRODUCT_KITCHEN_DEV_ASSETS").get()) }
}

// Separate M4B recipe/menu image. No runtime permission is issued by this exporter.
tasks.register<JavaExec>("exportProductKitchenMenuEnrollment") {
    dependsOn(tasks.named("testClasses"))
    classpath = sourceSets.getByName("test").runtimeClasspath
    mainClass.set("ar.com.faro.v5.maintenance.FaroProductKitchenMenuEnrollmentExport")
    doFirst { args(providers.environmentVariable("FARO_PRODUCT_KITCHEN_MENU_DEV_ASSETS").get()) }
}

// Independent synthetic-only SmartCompra write-root fixture; no grants from export.
tasks.register<JavaExec>("exportProductSmartCompraEnrollment") {
    dependsOn(tasks.named("testClasses"))
    classpath = sourceSets.getByName("test").runtimeClasspath
    mainClass.set("ar.com.faro.v5.maintenance.FaroProductSmartCompraEnrollmentExport")
    doFirst { args(providers.environmentVariable("FARO_PRODUCT_SMARTCOMPRA_DEV_ASSETS").get()) }
}

// Standalone synthetic historical comparison enrollment, no runtime grant.
tasks.register<JavaExec>("exportProductCommerceEnrollment") {
    dependsOn(tasks.named("testClasses"))
    classpath = sourceSets.getByName("test").runtimeClasspath
    mainClass.set("ar.com.faro.v5.maintenance.FaroProductCommerceEnrollmentExport")
    doFirst { args(providers.environmentVariable("FARO_PRODUCT_COMMERCE_DEV_ASSETS").get()) }
}
