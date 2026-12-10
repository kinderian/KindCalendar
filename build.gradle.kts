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
    compileOnly("org.graalvm.sdk:nativeimage:25.6.5.1") // macos only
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

val currentOs: OperatingSystem = OperatingSystem.current()
val isMac: Boolean = currentOs.isMacOsX
val isDebugMode: Boolean = gradle.startParameter.taskNames.any {
    it.equals("debug", ignoreCase = true) || it.equals("nativeDebug", ignoreCase = true)
}

if (isDebugMode) {
    gradle.startParameter.warningMode = WarningMode.All
    gradle.startParameter.logLevel = LogLevel.INFO
}

val generateBuildInfo = tasks.register("generateBuildInfo") {
    group = "build"
    description = "Generates build-info.properties with the debug flag."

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

val nativeModules: String = (javafx.modules + "javafx.graphics").distinct().joinToString(",")
val baseJvmArgs: List<String> = listOf("--enable-native-access=$nativeModules")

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

val nativeOutputDir = layout.buildDirectory.dir("native/nativeCompile")

val extractJavafxNatives = tasks.register<Copy>("extractJavafxNatives") {
    group = "build"
    description = "Extracts JavaFX native libraries next to the native image."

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
    into(nativeOutputDir)
}

/* macOS e o problema da thread 0: o AppKit exige a thread 0. O launcher Swift ocupa a thread 0 e
 inicia o Java (libkindcalendar.dylib) em outra thread. */
val compileSwiftLauncher = tasks.register<Exec>("compileSwiftLauncher") {
    group = "build"
    description = "Compiles the Swift launcher (macOS only)."

    onlyIf { isMac }

    val src = layout.projectDirectory.file("launcher/main.swift")
    val out = nativeOutputDir.map { it.file("KindCalendarLauncher") }

    inputs.file(src)
    outputs.file(out)

    doFirst {
        out.get().asFile.parentFile.mkdirs()
    }

    commandLine("swiftc", src.asFile.absolutePath, "-o", out.get().asFile.absolutePath)
}

tasks.matching { it.name == "nativeCompile" }.configureEach {
    finalizedBy(extractJavafxNatives, compileSwiftLauncher)
}

graalvmNative {
    toolchainDetection.set(true)

    binaries {
        named("main") {
            mainClass.set("com.kinderian.Main")

            if (isMac) {
                sharedLibrary.set(true)
                imageName.set("libkindcalendar")
            } else {
                imageName.set(if (isDebugMode) "KindCalendar-debug" else "KindCalendar")
            }

            val nativeArgs = mutableListOf(
                "--enable-native-access=ALL-UNNAMED",
                "-H:CLibraryPath=."
            )

            if (isDebugMode) {
                nativeArgs.add("-H:+ReportExceptionStackTraces")
            } else {
                nativeArgs.add("-H:-ReportExceptionStackTraces")
            }

            if (currentOs.isLinux) {
                nativeArgs.add($$"-H:NativeLinkerOption=-Wl,-rpath,$ORIGIN")
            } else if (isMac) {
                nativeArgs.add("-H:NativeLinkerOption=-Wl,-rpath,@executable_path")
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
    group = "application"
    description = "Run the app on JVM and enable all logs."
    dependsOn("run")
}

tasks.register("nativeDebug") {
    group = "build"
    description = "Build native executable with all debug logs enabled."
    dependsOn("nativeCompile")
}