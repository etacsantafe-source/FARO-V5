plugins {
    id("faro.jvm-library")
}

dependencies {
    api(project(":kernel:contracts"))
    api(project(":owner:profile"))
    api(project(":owner:finance"))
    api(project(":owner:household"))
    api(project(":owner:objectives"))
    api(project(":owner:matters"))
    api(project(":owner:reminders"))
    api(project(":owner:monthlyplan"))

    implementation(project(":kernel:apply"))
    implementation(libs.androidx.sqlite)
    implementation(libs.androidx.sqlite.bundled)

    testImplementation(project(":kernel:runtime"))
    testImplementation(project(":workspace"))
    testImplementation(platform(libs.junit.bom))
    testImplementation(libs.junit.jupiter)
    testRuntimeOnly(libs.junit.platform.launcher)
}

// The isolated crash tests fork the genuine JVM with its test/runtime dependencies.
tasks.withType<org.gradle.api.tasks.testing.Test>().configureEach {
    doFirst { systemProperty("faro.reality.test.runtimeClasspath", classpath.asPath) }
}
