plugins { alias(libs.plugins.kotlin.jvm) }

dependencies {
    api(libs.coroutines.core)
    testImplementation(project(":core-testing"))
    testImplementation(libs.junit)
    testImplementation(libs.coroutines.test)
}
