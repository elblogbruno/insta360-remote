plugins {
    alias(libs.plugins.android.library)
    alias(libs.plugins.kotlin.android)
}

android { namespace = "dev.i360remote.location" }

dependencies {
    api(project(":core-domain"))
    implementation(libs.coroutines.android)
    implementation(libs.core.ktx)
}
