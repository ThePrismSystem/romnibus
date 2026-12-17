plugins {
    application
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.ktlint)
    alias(libs.plugins.detekt)
    alias(libs.plugins.kover)
}

kotlin {
    jvmToolchain(17)
}

application {
    mainClass.set("io.github.theprismsystem.romnibus.tools.BuildDataPackKt")
}

dependencies {
    implementation(project(":core"))
    implementation(libs.xz)

    testImplementation(libs.junit)
    testImplementation(libs.kotlin.test.junit)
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
