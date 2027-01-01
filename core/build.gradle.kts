plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.kotlin.serialization)
}

kotlin {
    compilerOptions {
        jvmTarget = org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17
    }
}

// Turns the exports of Open Food Facts into the product names that come with the app.
val tools: SourceSet by sourceSets.creating
kotlin.target.compilations.getByName("tools").associateWith(kotlin.target.compilations.getByName("main"))

tasks.register<JavaExec>("openFoodFacts") {
    description = "Rebuilds the product names from the Open Food Facts exports in -Pexports=<folder>."
    classpath = tools.runtimeClasspath
    mainClass = "io.github.barmy49.geogrocer.core.OpenFoodFactsKt"
    workingDir = rootDir
    maxHeapSize = "4g"
    jvmArgs("-Dstdout.encoding=UTF-8")
    args(providers.gradleProperty("exports").getOrElse("exports"))
}

java {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
}

dependencies {
    api(libs.serialization.json)
    testImplementation(libs.kotlin.test)
}
