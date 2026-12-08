plugins {
    alias(libs.plugins.android.library)
    alias(libs.plugins.kotlin.android)
}

android { namespace = "dev.i360remote.bluetooth" }

dependencies {
    api(project(":core-protocol"))
    implementation(libs.coroutines.android)
    implementation(libs.core.ktx)
}
