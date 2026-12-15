plugins {
    alias(libs.plugins.kotlin.jvm)
}

kotlin {
    jvmToolchain(17)
}

dependencies {
    testImplementation(libs.junit)
}

tasks.withType<Test>().configureEach {
    // Optional local file with the vendor's authentication constants; tests that need it are skipped without it.
    systemProperty("n88.interop", rootProject.file("interop.properties").absolutePath)
}
