plugins {
    alias(libs.plugins.android.library)
    alias(libs.plugins.kotlin.android)
}

android { namespace = "dev.i360remote.sync" }

dependencies {
    api(project(":core-domain"))
    api(libs.play.services.wearable)
    implementation(libs.coroutines.play.services)
    testImplementation(libs.junit)
}
