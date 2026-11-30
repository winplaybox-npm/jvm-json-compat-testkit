pluginManagement {
    repositories {
        mavenCentral()
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    repositoriesMode = RepositoriesMode.FAIL_ON_PROJECT_REPOS
    repositories { mavenCentral() }
}

rootProject.name = "jvm-json-compat-testkit"
include("core", "jackson", "kotlinx")
project(":core").name = "jvm-json-compat-testkit"
project(":jackson").name = "jvm-json-compat-testkit-jackson"
project(":kotlinx").name = "jvm-json-compat-testkit-kotlinx"
