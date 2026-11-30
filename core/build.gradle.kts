description = "Test kit that proves JVM serializers still read historical JSON fixtures and keep a stable wire format."

dependencies {
    testImplementation(platform(libs.junit.bom))
    testImplementation(libs.junit.jupiter)
    testRuntimeOnly(libs.junit.launcher)
}
