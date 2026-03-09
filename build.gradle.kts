plugins {
    java
    application
    id("com.github.jk1.dependency-license-report") version "3.1.1"
    id("org.openjfx.javafxplugin") version "0.1.0"
    id("org.beryx.jlink") version "2.25.0"
    id("antlr")
}

group = "org.rawedit"
version = "2.0 Alpha"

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

    // AI
    implementation("ai.djl:api:0.31.1")
    implementation("ai.djl.huggingface:tokenizers:0.31.0")
    implementation("ai.djl.onnxruntime:onnxruntime-engine:0.31.0")
    runtimeOnly("com.microsoft.onnxruntime:onnxruntime:1.19.2")

    // Test
    testImplementation("org.junit.jupiter:junit-jupiter-api:${junitVersion}")
    testRuntimeOnly("org.junit.jupiter:junit-jupiter-engine:${junitVersion}")
}

tasks.withType<Test> {
    useJUnitPlatform()
}

jlink {
    imageZip.set(layout.buildDirectory.file("/distributions/app-${javafx.platform.classifier}.zip"))
    options.set(listOf("--strip-debug", "--compress", "2", "--no-header-files", "--no-man-pages"))
    launcher {
        name = "app"
    }
}