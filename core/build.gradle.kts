plugins {
    `java-test-fixtures`
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.ktlint)
    alias(libs.plugins.detekt)
    alias(libs.plugins.kover)
    alias(libs.plugins.sqldelight)
}

kotlin {
    jvmToolchain(17)
}

dependencies {
    api(libs.sqldelight.runtime)
    api(libs.kotlinx.coroutines.core)
    implementation(libs.kotlinx.serialization.json)

    testFixturesImplementation(libs.junit)
    testFixturesImplementation(libs.kotlin.test.junit)

    testImplementation(libs.junit)
    testImplementation(libs.kotlin.test.junit)
    testImplementation(libs.sqldelight.sqlite.driver)
    testImplementation(libs.kotlinx.coroutines.test)
}

ktlint {
    filter {
        // SQLDelight's generated code isn't ours to format.
        exclude { it.file.path.contains("/build/generated/") }
    }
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
