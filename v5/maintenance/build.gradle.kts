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
