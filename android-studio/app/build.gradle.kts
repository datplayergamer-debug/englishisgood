plugins {
    alias(libs.plugins.android.application)
}

val authBaseUrl = providers.gradleProperty("authBaseUrl").getOrElse("http://127.0.0.1:8080/api/v1")
val releaseApiBaseUrl = providers.gradleProperty("releaseApiBaseUrl").getOrElse("https://api.example.invalid/api/v1")
val onlineDemo = providers.gradleProperty("onlineDemo").map { it.toBoolean() }.getOrElse(false)
val releaseApiUri = uri(releaseApiBaseUrl)
require(releaseApiUri.scheme == "https" && releaseApiUri.host != null && releaseApiUri.userInfo == null
        && releaseApiUri.query == null && releaseApiUri.fragment == null && !releaseApiBaseUrl.endsWith("/")) {
    "releaseApiBaseUrl must be an HTTPS base URL without credentials, query, fragment, or trailing slash."
}

android {
    namespace = "stu.edu.vn.improveyoureng"
    compileSdk {
        version = release(37)
    }

    defaultConfig {
        applicationId = "stu.edu.vn.improveyoureng"
        minSdk = 26
        targetSdk = 37
        versionCode = 1
        versionName = "1.0"

        testInstrumentationRunner = "stu.edu.vn.improveyoureng.TopicTestRunner"
    }

    buildFeatures { buildConfig = true }
    buildTypes {
        debug {
            buildConfigField("String", "API_BASE_URL", "\"$authBaseUrl\"")
        }
        release {
            if (onlineDemo) {
                applicationIdSuffix = ".online"
            }
            buildConfigField("String", "API_BASE_URL", "\"$releaseApiBaseUrl\"")
            optimization {
                enable = true
                packageScope = setOf("androidx.**", "kotlin.**", "kotlinx.**")
            }
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
}

dependencies {
    implementation(libs.activity.ktx)
    implementation(libs.appcompat)
    implementation(libs.constraintlayout)
    implementation(libs.material)
    implementation(libs.lifecycle.viewmodel)
    implementation(libs.lifecycle.livedata)
    implementation(libs.recyclerview)
    testImplementation(libs.junit)
    androidTestImplementation(libs.espresso.core)
    androidTestImplementation(libs.ext.junit)
}
