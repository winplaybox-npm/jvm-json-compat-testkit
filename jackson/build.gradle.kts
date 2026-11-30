description = "Jackson databind codec adapter for jvm-json-compat-testkit."

dependencies {
    api(project(":jvm-json-compat-testkit"))
    compileOnly(libs.jackson.databind)
    testImplementation(libs.jackson.databind)
    testImplementation(libs.jackson.jsr310)
    testImplementation(platform(libs.junit.bom))
    testImplementation(libs.junit.jupiter)
    testRuntimeOnly(libs.junit.launcher)
}
