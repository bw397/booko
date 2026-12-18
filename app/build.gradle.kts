plugins {
    application
    alias(libs.plugins.javafx)
}

repositories {
    mavenCentral()
}

dependencies {
    implementation(libs.jackson.databind)

    testImplementation(libs.junit.jupiter)
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

java {
    toolchain {
        languageVersion = JavaLanguageVersion.of(25)
    }
}

javafx {
    version = libs.versions.openjfx.get()
    modules("javafx.controls")
}

application {
    mainClass = "com.github.bw397.booko.App"
}

tasks.named<Test>("test") {
    useJUnitPlatform()
}

tasks.named("run") {
    notCompatibleWithConfigurationCache("org.openjfx.javafxplugin 0.1.0 reads task extensions at execution time")
}

tasks.register<Jar>("fatJar") {
    group = "build"
    description = "Assembles a self-contained jar with all runtime dependencies."
    archiveBaseName = "booko"
    archiveClassifier = "all"
    duplicatesStrategy = DuplicatesStrategy.EXCLUDE

    manifest {
        attributes["Main-Class"] = "com.github.bw397.booko.Launcher"
    }

    from(sourceSets.main.get().output)
    dependsOn(configurations.runtimeClasspath)
    from({
        configurations.runtimeClasspath.get()
            .filter { it.name.endsWith(".jar") }
            .map { zipTree(it) }
    }) {
        exclude("META-INF/*.SF", "META-INF/*.DSA", "META-INF/*.RSA", "META-INF/*.EC", "module-info.class", "META-INF/versions/*/module-info.class")
    }
}
