plugins {
    `java-test-fixtures`
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.ktlint)
    alias(libs.plugins.detekt)
    alias(libs.plugins.kover)
    alias(libs.plugins.sqldelight)
    alias(libs.plugins.animalsniffer)
}

kotlin {
    jvmToolchain(17)
}

dependencies {
    // core runs on Android from minSdk 29, where Java APIs newer than that don't exist.
    signature(libs.gummy.bears.api29) { artifact { type = "signature" } }

    api(libs.sqldelight.runtime)
    api(libs.kotlinx.coroutines.core)
    implementation(libs.kotlinx.serialization.json)
    // Commons Compress reads zip and 7z. It declares XZ (LZMA and LZMA2 in 7z) and zstd-jni (zstd in
    // zip) optional, so they're named here.
    implementation(libs.commons.compress)
    implementation(libs.xz)
    implementation(libs.zstd.jni)

    testFixturesImplementation(libs.junit)
    testFixturesImplementation(libs.commons.compress)
    testFixturesImplementation(libs.xz)
    testFixturesImplementation(libs.zstd.jni)
    testFixturesImplementation(libs.kotlin.test.junit)

    testImplementation(libs.junit)
    testImplementation(libs.kotlin.test.junit)
    testImplementation(libs.sqldelight.sqlite.driver)
    testImplementation(libs.kotlinx.coroutines.test)
}

animalsniffer {
    sourceSets = listOf(project.sourceSets["main"])
}

ktlint {
    filter {
        // SQLDelight's generated code isn't ours to format.
        exclude { it.file.path.contains("/build/generated/") }
    }
}

detekt {
    buildUponDefaultConfig = true
    config.setFrom(rootProject.file("config/detekt.yml"))
}

kover {
    reports {
        verify {
            rule {
                minBound(80)
            }
        }
    }
}

sqldelight {
    databases {
        create("RomnibusDatabase") {
            packageName.set("io.github.theprismsystem.romnibus.core.db")
            // Each released schema is kept as <version>.db, and every change after it needs a
            // migration that verifyMigrations checks against it, so journals from an older
            // release still open.
            schemaOutputDirectory.set(file("src/main/sqldelight/databases"))
            verifyMigrations.set(true)
        }
    }
}
