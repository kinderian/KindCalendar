java {
    toolchain {
        languageVersion.set(JavaLanguageVersion.of(25))
    }
}

plugins {
    application
    id("org.openjfx.javafxplugin") version "0.1.0"
}

group = "com.kinderian"
version = "1.0-SNAPSHOT"

repositories {
    mavenCentral()
}

dependencies {
    testImplementation(platform("org.junit:junit-bom:6.0.0"))
    testImplementation("org.junit.jupiter:junit-jupiter")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
    implementation("io.github.mkpaz:atlantafx-base:3.0.0")
}

javafx {
    version = "27.0.1.1"
    modules = listOf("javafx.controls")
}

val isDebugMode = gradle.startParameter.taskNames.any { it.equals("debug", ignoreCase = true) }

if (isDebugMode) {
    gradle.startParameter.warningMode = WarningMode.All
    gradle.startParameter.logLevel = LogLevel.INFO
}

application {
    mainClass.set("com.kinderian.Main")

    val nativeModules = (javafx.modules + "javafx.graphics").distinct().joinToString(",")
    val jvmArgs = mutableListOf("--enable-native-access=$nativeModules")

    if (isDebugMode) {
        jvmArgs.add("-Djavafx.verbose=true")
        jvmArgs.add("-Dprism.verbose=true")
        jvmArgs.add("-Dapp.debug=true")
    }

    applicationDefaultJvmArgs = jvmArgs
}

tasks.register("debug") {
    group = "application"
    description = "Run the app and enable all logs."
    dependsOn("run")
}

tasks.test {
    useJUnitPlatform()
}