plugins {
    application
    id("org.openjfx.javafxplugin") version "0.1.0"
}

java {
    toolchain {
        languageVersion.set(JavaLanguageVersion.of(25))
    }
}

group = "com.kinderian"
version = "1.0-SNAPSHOT"

repositories {
    mavenCentral()
}

dependencies {
    implementation("io.github.mkpaz:atlantafx-base:3.0.0")
    implementation(platform("io.projectreactor:reactor-bom:2026.0.0"))
    implementation("io.projectreactor:reactor-core")

    testImplementation(platform("org.junit:junit-bom:6.0.0"))
    testImplementation("org.junit.jupiter:junit-jupiter")
    testImplementation("io.projectreactor:reactor-test")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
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

val nativeModules = (javafx.modules + "javafx.graphics").distinct().joinToString(",")
val baseJvmArgs = listOf("--enable-native-access=$nativeModules")

application {
    mainClass.set("com.kinderian.Main")

    val appJvmArgs = baseJvmArgs.toMutableList()
    if (isDebugMode) {
        appJvmArgs.add("-Djavafx.verbose=true")
        appJvmArgs.add("-Dprism.verbose=true")
        appJvmArgs.add("-Dapp.debug=true")
    }

    applicationDefaultJvmArgs = appJvmArgs
}

tasks.withType<JavaCompile>().configureEach {
    options.encoding = "UTF-8"
}

tasks.test {
    useJUnitPlatform()
    jvmArgs(baseJvmArgs)
}

tasks.register("debug") {
    description = "Run the app and enable all logs."
    dependsOn("run")
}