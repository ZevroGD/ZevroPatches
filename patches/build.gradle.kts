group = "app.zevro"
version = providers.gradleProperty("version").orElse("0.0.0").get()

patches {
    about {
        name = "Zevro Patches"
        description = "Morphe patches for Android apps, with app-specific tweaks and quality-of-life improvements."
        source = "https://github.com/ZevroGD/ZevroPatches"
        author = "Zevro"
        contact = "https://github.com/ZevroGD"
        website = "https://github.com/ZevroGD/ZevroPatches"
        license = "GPLv3"
    }
}

java {
    // The Morphe plugin compiles for Java 11 (the target on Android). Keep the source level in step, because
    // javac rejects a source level that is newer than the target level.
    sourceCompatibility = JavaVersion.VERSION_11
}

dependencies {
    testImplementation(kotlin("test-junit5"))
    testRuntimeOnly("org.junit.jupiter:junit-jupiter-engine:5.10.2")
}

tasks.test {
    useJUnitPlatform()

    // Keep compiled patch classes off the test runtime classpath so the loader
    // must discover the patch from the .mpp archive itself.
    classpath = files(sourceSets.test.get().output, configurations.testRuntimeClasspath)

    // Pass an absolute path instead of relying on Gradle's test working directory.
    systemProperty("mpp.bundle.dir", layout.buildDirectory.dir("libs").get().asFile.absolutePath)

    // Preserve the complete loader exception and its nested cause in CI output.
    testLogging {
        events("failed")
        exceptionFormat = org.gradle.api.tasks.testing.logging.TestExceptionFormat.FULL
        showExceptions = true
        showCauses = true
        showStackTraces = true
    }
}
