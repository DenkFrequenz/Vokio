/*
 * Copyright (C) 2022-2025 The FlorisBoard Contributors
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 * http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

plugins {
    alias(libs.plugins.agp.application) apply false
    alias(libs.plugins.agp.library) apply false
    alias(libs.plugins.agp.test) apply false
    alias(libs.plugins.kotlin.android) apply false
    alias(libs.plugins.kotlin.jvm) apply false
    alias(libs.plugins.kotlin.plugin.compose) apply false
    alias(libs.plugins.kotlin.serialization) apply false
    alias(libs.plugins.kotlinx.kover) apply false
    alias(libs.plugins.ksp) apply false
    alias(libs.plugins.mikepenz.aboutlibraries) apply false
}

// Keep every consumer (including transitive Android variants) on locally compiled JetPref UI.
allprojects {
    configurations.configureEach {
        resolutionStrategy.dependencySubstitution {
            for (component in listOf("material-ui", "datastore-ui")) {
                substitute(module("dev.patrickgold.jetpref:jetpref-$component"))
                    .using(project(":lib:jetpref-$component"))
                substitute(module("dev.patrickgold.jetpref:jetpref-$component-android"))
                    .using(project(":lib:jetpref-$component"))
            }
        }
    }
}

// Experimental Compose APIs are not a binary contract: compile all UI consumers together.
tasks.register("verifyComposeUiLinkage") {
    doLast {
        val consumers = listOf(":app", ":lib:compose", ":lib:jetpref-material-ui", ":lib:jetpref-datastore-ui")
        fun components(path: String, configuration: String) = project(path).configurations
            .getByName(configuration).incoming.resolutionResult.allComponents
        val runtime = components(":app", "releaseRuntimeClasspath")
        check(runtime.none {
            val id = it.id
            id is org.gradle.api.artifacts.component.ModuleComponentIdentifier &&
                id.group == "dev.patrickgold.jetpref" &&
                (id.module.startsWith("jetpref-material-ui") || id.module.startsWith("jetpref-datastore-ui"))
        }) { "Precompiled JetPref UI must not re-enter the release APK" }
        val materialVersion = runtime.single { it.moduleVersion?.group == "androidx.compose.material3" && it.moduleVersion?.name == "material3-android" }.moduleVersion!!.version
        for (consumer in consumers) {
            val version = components(consumer, "releaseCompileClasspath").single {
                it.moduleVersion?.group == "androidx.compose.material3" && it.moduleVersion?.name == "material3-android"
            }.moduleVersion!!.version
            check(version == materialVersion) { "Material3 compile/runtime mismatch in $consumer: $version / $materialVersion" }
        }
        println("JetPref UI compiled locally; Material3 $materialVersion aligned across all UI consumers.")
    }
}
