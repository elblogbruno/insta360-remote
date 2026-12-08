plugins {
    alias(libs.plugins.android.library)
    alias(libs.plugins.kotlin.android)
}

android { namespace = "dev.i360remote.runtime" }

dependencies {
    api(project(":core-domain"))
    api(project(":core-protocol"))
    api(project(":core-bluetooth"))
    api(project(":core-location"))
    api(project(":core-storage"))
    api(project(":core-sync"))
    api(project(":core-testing"))
    api(libs.coroutines.android)
    api(libs.core.ktx)
    implementation(libs.lifecycle.service)
    // play-services-wearable y androidx.wear arrastran Fragment 1.0; las ActivityResult API exigen ≥ 1.3.
    api(libs.fragment)
}
