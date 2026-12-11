import org.gradle.internal.os.OperatingSystem

plugins {
    application
    id("org.openjfx.javafxplugin") version "0.1.0"
    id("org.graalvm.buildtools.native") version "1.1.20"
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

val currentOs = OperatingSystem.current()
val isDebugMode = gradle.startParameter.taskNames.any {
    it.equals("debug", ignoreCase = true) || it.equals("nativeDebug", ignoreCase = true)
}

if (isDebugMode) {
    gradle.startParameter.warningMode = WarningMode.All
    gradle.startParameter.logLevel = LogLevel.INFO
}

val generateBuildInfo by tasks.registering {
    val outputDir = layout.buildDirectory.dir("generated/resources/build-info")
    outputs.dir(outputDir)
    outputs.upToDateWhen { false }
    doLast {
        val file = outputDir.get().file("build-info.properties").asFile
        file.parentFile.mkdirs()
        file.writeText("app.debug=$isDebugMode\n")
    }
}

sourceSets {
    main {
        resources.srcDir(generateBuildInfo)
    }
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

val extractJavafxNatives by tasks.registering(Copy::class) {
    val nativeDir = layout.buildDirectory.dir("native/nativeCompile")
    val nativeExt = when {
        currentOs.isWindows -> "dll"
        currentOs.isMacOsX -> "dylib"
        else -> "so"
    }

    from({
        configurations.runtimeClasspath.get()
            .filter { it.name.startsWith("javafx-") && it.name.endsWith(".jar") }
            .map { zipTree(it) }
    }) {
        include("**/*.$nativeExt")
        eachFile {
            path = name
        }
        includeEmptyDirs = false
    }
    into(nativeDir)
}

tasks.matching { it.name == "nativeCompile" }.configureEach {
    finalizedBy(extractJavafxNatives)
}

graalvmNative {
    toolchainDetection.set(true)

    binaries {
        named("main") {
            imageName.set(if (isDebugMode) "KindCalendar-debug" else "KindCalendar")
            mainClass.set("com.kinderian.Main")

            val nativeArgs = mutableListOf(
                "--enable-native-access=ALL-UNNAMED",
                "-H:CLibraryPath=."
            )

            if (isDebugMode) {
                nativeArgs.add("-H:+ReportExceptionStackTraces")
                nativeArgs.add("-H:+UnlockExperimentalVMOptions")
                nativeArgs.add("-H:GenerateDebugInfo=1")
                nativeArgs.add("-H:-StripDebugInfo")
                nativeArgs.add("-H:+PreserveFramePointer")
            } else {
                nativeArgs.add("-H:+UnlockExperimentalVMOptions")
                nativeArgs.add("-H:-ReportExceptionStackTraces")
                nativeArgs.add("-H:GenerateDebugInfo=0")
                nativeArgs.add("-H:+StripDebugInfo")
            }

            if (currentOs.isLinux) {
                nativeArgs.add("-H:NativeLinkerOption=-Wl,-rpath,\$ORIGIN")
            } else if (currentOs.isWindows) {
                if (isDebugMode) {
                    nativeArgs.add("-H:NativeLinkerOption=/SUBSYSTEM:CONSOLE")
                } else {
                    nativeArgs.add("-H:NativeLinkerOption=/SUBSYSTEM:WINDOWS")
                    nativeArgs.add("-H:NativeLinkerOption=/ENTRY:mainCRTStartup")
                }
            }

            buildArgs.addAll(nativeArgs)
        }
    }

    agent {
        defaultMode.set("standard")
    }
}

tasks.withType<JavaCompile>().configureEach {
    options.encoding = "UTF-8"
}

tasks.test {
    useJUnitPlatform()
    jvmArgs(baseJvmArgs)
}

tasks.register("debug") {
    description = "Run the app on JVM and enable all logs."
    dependsOn("run")
}

tasks.register("nativeDebug") {
    description = "Build native executable with all debug logs enabled."
    dependsOn("nativeCompile")
}