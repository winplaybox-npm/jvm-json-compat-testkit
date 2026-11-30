plugins {
    alias(libs.plugins.kotlin.jvm) apply false
    alias(libs.plugins.kotlin.serialization) apply false
}

val stagingRepo = layout.buildDirectory.dir("staging-deploy")

subprojects {
    apply(plugin = "java-library")
    apply(plugin = "maven-publish")
    apply(plugin = "signing")

    group = rootProject.group
    version = rootProject.version

    extensions.configure<JavaPluginExtension> {
        withSourcesJar()
        withJavadocJar()
    }
    tasks.withType<JavaCompile>().configureEach {
        options.release = 17
        options.encoding = "UTF-8"
        options.compilerArgs.addAll(listOf("-Xlint:all", "-Werror"))
    }
    tasks.withType<Javadoc>().configureEach {
        (options as StandardJavadocDocletOptions).addStringOption("Xdoclint:all,-missing", "-quiet")
    }
    tasks.withType<Test>().configureEach {
        useJUnitPlatform()
        // Tests must never rewrite snapshots unless the developer asks for it.
        environment("JSONCOMPAT_UPDATE", "")
        systemProperty("jsoncompat.update", "false")
    }
    tasks.withType<Jar>().configureEach {
        isPreserveFileTimestamps = false
        isReproducibleFileOrder = true
    }

    extensions.configure<PublishingExtension> {
        publications.create<MavenPublication>("maven") {
            from(components["java"])
            pom {
                name = project.name
                description = provider { project.description }
                url = "https://github.com/winplaybox-npm/jvm-json-compat-testkit"
                licenses {
                    license {
                        name = "MIT"
                        url = "https://opensource.org/license/mit"
                    }
                }
                developers {
                    developer {
                        id = "winplaybox"
                        name = "Winplaybox"
                        url = "https://github.com/winplaybox-npm"
                    }
                }
                scm {
                    url = "https://github.com/winplaybox-npm/jvm-json-compat-testkit"
                    connection = "scm:git:https://github.com/winplaybox-npm/jvm-json-compat-testkit.git"
                    developerConnection = "scm:git:ssh://git@github.com/winplaybox-npm/jvm-json-compat-testkit.git"
                }
            }
        }
        repositories {
            maven {
                name = "staging"
                url = uri(stagingRepo)
            }
        }
    }
    extensions.configure<SigningExtension> {
        val key = providers.environmentVariable("SIGNING_KEY").orNull
        if (key != null) {
            useInMemoryPgpKeys(key, providers.environmentVariable("SIGNING_PASSWORD").orNull)
            sign(extensions.getByType<PublishingExtension>().publications)
        }
    }
}
