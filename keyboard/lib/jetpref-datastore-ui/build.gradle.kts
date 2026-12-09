import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.agp.library)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.plugin.compose)
}
kotlin { compilerOptions { jvmTarget.set(JvmTarget.JVM_11) } }
android {
    namespace = "dev.patrickgold.jetpref.datastore.ui"
    compileSdk = providers.gradleProperty("projectCompileSdk").get().toInt()
    defaultConfig { minSdk = providers.gradleProperty("projectMinSdk").get().toInt() }
    compileOptions { sourceCompatibility = JavaVersion.VERSION_11; targetCompatibility = JavaVersion.VERSION_11 }
    buildFeatures { compose = true }
}
dependencies {
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material.icons)
    implementation(libs.androidx.compose.ui)

    implementation(libs.androidx.core.ktx)
    implementation(libs.patrickgold.jetpref.datastore.model)
    implementation(project(":lib:jetpref-material-ui"))
}
