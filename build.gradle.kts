plugins {
    java
    application
    id("org.openjfx.javafxplugin") version "0.0.13"
    id("org.beryx.jlink") version "2.25.0"
    id("antlr")
}

group = "org.rawedit"
version = "2.0 Alpha"

repositories {
    mavenCentral()
}

val junitVersion = "5.12.1"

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