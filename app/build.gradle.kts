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
