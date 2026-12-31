import org.gradle.internal.extensions.core.extra
import java.util.Locale.getDefault

plugins {
    java
    application
    id("com.github.jk1.dependency-license-report") version "3.1.1"
    id("org.openjfx.javafxplugin") version "0.1.0"
    id("org.beryx.runtime") version "2.0.1"
    id("antlr")
}

group = "org.rawedit"
version = "2.1"
description = "A modding IDE for Star Wars: Empire at War. All editors in one programm with additional features."
project.extra["author"] = "MeisterReporter"
project.extra["release"] = "2026.4"

repositories {
    mavenCentral()
}

val junitVersion = "5.12.1"

val lwjglVersion = "3.4.0"
val lwjglNatives = Pair(
    System.getProperty("os.name")!!,
    System.getProperty("os.arch")!!
).let { (name, arch) ->
    when {
        arrayOf("Linux", "SunOS", "Unit").any { name.startsWith(it) } ->
            if (arrayOf("arm", "aarch64").any { arch.startsWith(it) })
                "natives-linux${if (arch.contains("64") || arch.startsWith("armv8")) "-arm64" else "-arm32"}"
            else if (arch.startsWith("ppc"))
                "natives-linux-ppc64le"
            else if (arch.startsWith("riscv"))
                "natives-linux-riscv64"
            else
                "natives-linux"

        arrayOf("Windows").any { name.startsWith(it) } ->
            if (arch.contains("64"))
                "natives-windows${if (arch.startsWith("aarch64")) "-arm64" else ""}"
            else
                "natives-windows-x86"

        else ->
            throw Error("Unrecognized or unsupported platform. Please set \"lwjglNatives\" manually")
    }
}

java {
    toolchain {
        languageVersion = JavaLanguageVersion.of(21)
    }
}

// The version is only kept in this file; the program reads it from here (see Globals)
tasks.processResources {
    val values = mapOf("version" to project.version.toString(), "release" to project.extra["release"].toString())
    inputs.properties(values)
    filesMatching("org/rawedit/unitseditor/version.properties") { expand(values) }
}

tasks.withType<JavaCompile> {
    options.encoding = "UTF-8"
}

application {
    mainClass.set("org.rawedit.unitseditor.Launcher")
}

javafx {
    version = "21.0.6"
    modules = listOf("javafx.controls", "javafx.fxml", "javafx.web", "javafx.swing")
    // Includes the dependencies for the current platform
}

configurations.all {
    // pty4j's optional serial-port ("purejavacomm") support isn't published to Maven Central and isn't needed for
    // spawning local shell processes - strip it wherever it's pulled in transitively.
    exclude(group = "org.jetbrains.pty4j", module = "purejavacomm")
}

dependencies {
    // JavaFX
    implementation("org.controlsfx:controlsfx:11.2.2")
    // Debugging - Remove for production
    implementation("net.raumzeitfalle.fx:scenic-view:11.0.2")
    // https://mvnrepository.com/artifact/org.fxmisc.richtext/richtextfx
    implementation("org.fxmisc.richtext:richtextfx:0.11.7")

    // Apache
    implementation("commons-io:commons-io:2.21.0")
    implementation("org.apache.commons:commons-math3:3.6.1")
    implementation("org.apache.commons:commons-lang3:3.20.0")
    implementation("org.apache.xmlgraphics:batik-transcoder:1.19")
    implementation("org.apache.xmlgraphics:batik-codec:1.19")
    implementation("org.apache.tika:tika-core:3.2.3")

    // Jetbrains
    implementation("org.jetbrains:annotations:15.0")

    // Google
    implementation("com.google.code.gson:gson:2.13.2")
    // JSON
    implementation("org.json:json:20251224")

    // Markdown Support: Commonmark
    implementation("org.commonmark:commonmark:0.27.0")
    implementation("org.commonmark:commonmark-ext-gfm-tables:0.27.0")

    // Parser
    implementation("org.antlr:antlr4-runtime:4.13.2")
    antlr("org.antlr:antlr4:4.13.2")

    // OkHttp
    implementation("com.squareup.okhttp3:okhttp:5.3.2")

    // Emoji Support
    implementation("com.vdurmont:emoji-java:5.1.1")

    // LWJGL Core
    implementation(platform("org.lwjgl:lwjgl-bom:3.3.3"))

    implementation("org.lwjgl:lwjgl")
    implementation("org.lwjgl:lwjgl-opengl")
    implementation("org.lwjgl:lwjgl-glfw")
    implementation("org.lwjgl:lwjgl-stb")

    // Natives (Windows, Mac, Linux)
    runtimeOnly("org.lwjgl", "lwjgl", classifier = lwjglNatives)
    runtimeOnly("org.lwjgl", "lwjgl-glfw", classifier = lwjglNatives)
    runtimeOnly("org.lwjgl", "lwjgl-opengl", classifier = lwjglNatives)
    runtimeOnly("org.lwjgl", "lwjgl-stb", classifier = lwjglNatives)

    // JOML
    implementation("org.joml:joml:1.10.5")

    // JNA
    implementation("net.java.dev.jna:jna:5.18.1")
    implementation("net.java.dev.jna:jna-platform:5.18.1")

    // Dom4J
    implementation("org.dom4j:dom4j:2.2.0")

    // Terminal (JediTermFX - pure JavaFX terminal emulator backed by pty4j)
    implementation("com.techsenger.jeditermfx:jeditermfx-core:1.1.0")
    implementation("com.techsenger.jeditermfx:jeditermfx-ui:1.1.0")
    implementation("org.jetbrains.pty4j:pty4j:0.12.25")

    // MP3 decoder in pure Java (LGPL)
    implementation("javazoom:jlayer:1.0.1")

    // AI
    implementation("ai.djl:api:0.31.1")
    implementation("ai.djl.huggingface:tokenizers:0.31.0")
    implementation("ai.djl.onnxruntime:onnxruntime-engine:0.31.0")
    runtimeOnly("com.microsoft.onnxruntime:onnxruntime:1.19.2")

    // Test
    testImplementation("org.junit.jupiter:junit-jupiter-api:${junitVersion}")
    testRuntimeOnly("org.junit.jupiter:junit-jupiter-engine:${junitVersion}")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher:1.12.1")
}

// The guide for people is also what the agents read
tasks.processResources {
    from("docs/eaw-advanced-modding.md") { into("org/rawedit/unitseditor/docs") }
}

tasks.withType<Test> {
    useJUnitPlatform()
    testLogging {
        events("failed", "skipped")
        exceptionFormat = org.gradle.api.tasks.testing.logging.TestExceptionFormat.FULL
    }
    // The round trip tests hold several copies of large files
    maxHeapSize = "4g"
    // The tests read thousands of files, one class does not depend on another
    maxParallelForks = (Runtime.getRuntime().availableProcessors() / 4).coerceIn(1, 4)
    // Tests never touch the settings of the user and never use the speakers
    systemProperty("user.home", layout.buildDirectory.dir("test-home").get().asFile.absolutePath)
    systemProperty("unitseditor.audio.silent", "true")
}

// -----------------------------------------------------------------------
// Custom runtime image configuration (org.beryx.runtime)
// -----------------------------------------------------------------------
// Produces a self-contained distribution that bundles:
//   1. A custom, trimmed-down JRE (built via jlink under the hood)
//   2. All runtime dependencies on the classpath (no module-info required)
//   3. The native libraries already declared above (LWJGL, JNA, ONNX Runtime)
//   4. A generated platform launcher script/executable
//
// End users do NOT need a separately installed JDK/JRE to run the app.
//
// IMPORTANT: jlink/jpackage are platform-specific tools. Running
// `./gradlew runtimeZip` or `./gradlew jpackage` on Windows produces a
// Windows image; running it on Linux produces a Linux image. Cross-building
// (e.g. building the Windows package from Linux) is NOT supported -- you
// need to run the build on each target OS (locally or via separate CI
// runners for Windows and Linux).
runtime {
    // jlink and jpackage come from the JDK that compiles the program. The Java that runs Gradle may be a plain JRE.
    val jdk = javaToolchains.compilerFor(java.toolchain).get().metadata.installationPath.asFile.absolutePath
    javaHome.set(jdk)

    options.set(
        listOf(
            "--strip-debug",
            "--compress", "2",
            "--no-header-files",
            "--no-man-pages"
        )
    )

    // Explicit JDK modules required at runtime that the plugin's static
    // bytecode analysis (jdeps) cannot always detect automatically -- for
    // example, modules pulled in reflectively or only on certain code paths
    // by third-party libraries (java.management for various monitoring/
    // logging libs, java.naming for some HTTP/JNDI lookups, java.sql in
    // case Apache Tika or similar touches JDBC types on the classpath).
    // If the packaged image fails at startup with a
    // "java.lang.NoClassDefFoundError" or "module not found" error,
    // add the missing module name to this list.
    modules.set(
        listOf(
            "java.compiler",
            "java.datatransfer",
            "java.desktop",
            "java.instrument",
            "jdk.httpserver",
            "java.logging",
            "java.management",
            "java.naming",
            "java.net.http",
            "java.prefs",
            "java.rmi",
            "java.scripting",
            "java.sql",
            "java.xml",
            "jdk.attach",
            "jdk.jsobject",
            "jdk.management",
            "jdk.unsupported",
            "jdk.unsupported.desktop",
            "jdk.xml.dom"

        )
    )

    launcher {
        // name = "app"
    }

    // Convert version to numeric, to avoid issues with invalid characters inside the version string.
    val jpackageAppVersion = when {
        System.getProperty("os.name").startsWith("Windows") -> {
            project.version.toString()
                .replace(Regex("[^0-9. ]"), "")
                .trim()
                .ifEmpty { "2.0" }
        }

        else -> {
            project.extra["release"].toString()
                .replace(Regex("[^0-9. ]"), "")
                .trim()
                .ifEmpty { "2.0" }
        }
    }

    // Icons
    val iconPath = when {
        System.getProperty("os.name").startsWith("Windows") -> {
            file("src/main/resources/org/rawedit/unitseditor/assets/logo.ico")
        }

        else -> {
            file("src/main/resources/org/rawedit/unitseditor/assets/logo.png")
        }
    }
    val iconOptions = if (iconPath.exists()) listOf("--icon", iconPath.absolutePath) else emptyList()

    // Metadata
    val licenseFile = file("LICENSE")
    val website = "https://github.com/MeisterReporter/unitseditor-v2"
    val metadataOptions = listOf(
        "--description", project.description.toString(),
        "--about-url", website,
        "--vendor", project.extra["author"].toString(),
        "--icon", iconPath.absolutePath,
    ) + if (licenseFile.exists()) {
        listOf(
            "--license-file", licenseFile.absolutePath,
        )
    } else {
        emptyList()
    } + when {
        System.getProperty("os.name").startsWith("Windows") -> {
            listOf(
                "--win-menu",
                "--win-menu-group", "Development",
                "--win-shortcut-prompt"
            )
        }

        else -> {
            listOf(
                "--linux-rpm-license-type", "GPLv3",
                "--linux-app-category", "Development",
                "--linux-menu-group", "Development",
                "--linux-shortcut"
            )
        }
    }

    val displayNameOptions = when {
        System.getProperty("os.name").startsWith("Windows") -> {
            emptyList()
        }

        else -> {
            listOf(
                "--linux-package-name", rootProject.name.lowercase(getDefault())
            )
        }
    }


    // jpackage produces a native, double-clickable application bundle
    // (.exe installer/app-image on Windows, .deb/AppImage-able dir on Linux)
    // around the runtime image created above.
    jpackage {
        jpackageHome = jdk
        imageName = "Units Editor IDE %s".format(project.extra["release"].toString())
        appVersion = jpackageAppVersion
        imageOptions = iconOptions
        installerOptions = iconOptions + metadataOptions + displayNameOptions
        // installerType is platform-specific; uncomment/set per OS build:
        //   Windows -> "exe" or "msi"
        //   Linux   -> "deb" or "rpm"
        // Leaving it unset produces a plain app-image (a runnable folder)
        // on every platform, which is the safest default for a first setup.
    }
}

tasks.named("runtimeZip") {
    // Bundles the generated runtime image into a single distributable .zip
    // under build/image-<platform>.zip
    dependsOn("jar")
}

// Classpath of the tests for tools/ui-probe.sh
tasks.register("writeTestClasspath") {
    val classpath = sourceSets.test.get().runtimeClasspath
    val output = layout.buildDirectory.file("test-classpath.txt")
    doLast { output.get().asFile.writeText(classpath.asPath) }
}
