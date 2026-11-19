import groovy.json.JsonSlurper

plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.android.library) apply false
    alias(libs.plugins.kotlin.android) apply false
    alias(libs.plugins.kotlin.serialization) apply false
}

// The controller module reports this version (BuildConfig.VERSION)
version = (JsonSlurper().parse(file("controller.json")) as Map<*, *>)["ref"] as String
