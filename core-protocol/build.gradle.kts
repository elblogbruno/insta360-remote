plugins { alias(libs.plugins.kotlin.jvm) }

dependencies {
    api(project(":core-domain"))
    testImplementation(libs.junit)
    testImplementation(libs.coroutines.test)
}
