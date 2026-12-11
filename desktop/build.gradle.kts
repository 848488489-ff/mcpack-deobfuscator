import org.jetbrains.compose.desktop.application.dsl.TargetFormat
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    kotlin("jvm")
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.compose")
}

repositories {
    mavenCentral()
    google()
}

dependencies {
    implementation(compose.desktop.currentOs)
    implementation(compose.material3)
    implementation(compose.materialIconsExtended)
}

kotlin {
    jvmToolchain(27)
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_11)
    }
}

java {
    toolchain {
        languageVersion.set(JavaLanguageVersion.of(27))
    }
}

// Compile both Java and Kotlin to JVM 11 (Compose runtime requires 11+);
// the toolchain provides JDK 27 while the bytecode stays compatible.
tasks.withType<JavaCompile>().configureEach {
    options.release.set(11)
}

sourceSets {
    main {
        // Reuse the desktop core engine sources (pure Java) and the shared
        // Compose UI (Kotlin). The resources (message bundles, version.json)
        // are bundled so the JAR works standalone.
        java.srcDirs("../src")
        kotlin.srcDir("../ui-shared")
        resources {
            srcDirs("../src", "..")
            include("messages_*.properties", "version.json", "LICENSE")
            exclude("**/*.java", "**/*.class", "**/*.kt", "**/build/**",
                    "**/.gradle/**", "**/out/**", "**/*.jar", "**/__MACOSX/**")
        }
    }
}

compose.desktop {
    application {
        mainClass = "com.github._848488489_ff.mcpack_deobfuscator.DesktopMainKt"
        nativeDistributions {
            targetFormats(TargetFormat.Msi, TargetFormat.Dmg, TargetFormat.Deb)
            packageName = "mcpack-deobfuscator"
            packageVersion = "1.3.0"
        }
    }
}

// Self-contained runnable JAR (the self-update target). Includes the Compose
// runtime and the core engine, so `java -jar mcpack-deobfuscator.jar` works.
tasks.register<Jar>("fatJar") {
    group = "build"
    description = "Build the self-contained mcpack-deobfuscator.jar"
    archiveFileName.set("mcpack-deobfuscator.jar")
    duplicatesStrategy = DuplicatesStrategy.EXCLUDE
    manifest {
        attributes["Main-Class"] = "com.github._848488489_ff.mcpack_deobfuscator.DesktopMainKt"
    }
    from(sourceSets.main.get().output)
    dependsOn(configurations.runtimeClasspath)
    from({
        configurations.runtimeClasspath.get()
            .filter { it.name.endsWith(".jar") }
            .map { zipTree(it) }
    })
    exclude("META-INF/*.SF", "META-INF/*.DSA", "META-INF/*.RSA", "META-INF/INDEX.LIST")
}
