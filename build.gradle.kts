plugins {
    kotlin("jvm") version "2.2.21"
    kotlin("plugin.spring") version "2.2.21"
    id("org.springframework.boot") version "4.0.5"
    id("io.spring.dependency-management") version "1.1.7"
}

group = "com.github.airshhlay"
version = "0.0.1-SNAPSHOT"
description = "happy-bot"

java {
    toolchain {
        languageVersion = JavaLanguageVersion.of(17)
    }
}

repositories {
    mavenCentral()
    maven("https://jitpack.io")
}

dependencies {
    // Kotlin
    implementation("org.jetbrains.kotlin:kotlin-reflect")
    implementation("com.fasterxml.jackson.module:jackson-module-kotlin")

    // Spring Boot
    implementation("org.springframework.boot:spring-boot-starter-web")
    implementation("org.springframework.boot:spring-boot-starter-data-jdbc")
    implementation("org.springframework.boot:spring-boot-starter-actuator")

    // SQLite
    runtimeOnly("org.xerial:sqlite-jdbc")

    // HTTP client for VA API
    implementation("com.squareup.okhttp3:okhttp:4.12.0")

    // Retrofit for Telegram bot
    implementation("com.squareup.retrofit2:retrofit:2.11.0")

    // HTML parsing for scrape analysis + execution
    implementation("org.jsoup:jsoup:1.18.1")

    // Telegram bot
    implementation("io.github.kotlin-telegram-bot.kotlin-telegram-bot:telegram:6.2.0")

    // Coroutines (transitive via telegram lib; declare explicitly for compile access)
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-core")

    // Test
    testImplementation("org.springframework.boot:spring-boot-starter-test")
    testImplementation("org.jetbrains.kotlin:kotlin-test-junit5")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

kotlin {
    compilerOptions {
        freeCompilerArgs.addAll("-Xjsr305=strict", "-Xannotation-default-target=param-property")
    }
}

tasks.withType<Test> {
    useJUnitPlatform()
}
