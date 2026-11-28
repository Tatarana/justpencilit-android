import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.ksp)
}

android {
    namespace = "com.tatarana.justpencilit"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.tatarana.justpencilit"
        // Android 10+: cobre a enorme maioria dos celulares em uso e já traz
        // criptografia de disco por arquivo (FBE) ligada de fábrica.
        minSdk = 29
        targetSdk = 35
        versionCode = 1
        versionName = "0.1.0"
    }

    // Assinatura de release: lida de keystore.properties (fora do git). Sem o
    // arquivo, a release sai sem assinatura — serve pra testar o build, não
    // pra publicar. Como criar: docs/RELEASE.md.
    val keystoreFile = rootProject.file("keystore.properties")
    val releaseSigning = if (keystoreFile.exists()) {
        val props = Properties().apply { keystoreFile.inputStream().use(::load) }
        signingConfigs.create("release") {
            storeFile = rootProject.file(props.getProperty("storeFile"))
            storePassword = props.getProperty("storePassword")
            keyAlias = props.getProperty("keyAlias")
            keyPassword = props.getProperty("keyPassword")
        }
    } else {
        null
    }

    buildTypes {
        release {
            releaseSigning?.let { signingConfig = it }
            // R8: encolhe e ofusca. As regras do protocolo de sincronização
            // estão em proguard-rules.pro. Testar SEMPRE a release minificada
            // antes de publicar (sincronizar, gravar, abrir a estante).
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }
    testOptions {
        // Robolectric: Room, SharedPreferences e Context de verdade na JVM.
        unitTests.isIncludeAndroidResources = true
        unitTests.all {
            // Teste de ponta a ponta com o relay e o simulador do iPad de
            // verdade (RelayEndToEndTest). Só roda com
            //   ./gradlew testDebugUnitTest -PrelayRepo=../justpencilit-relay
            it.systemProperty("relayRepo", project.findProperty("relayRepo")?.toString() ?: "")
        }
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }
}

ksp {
    arg("room.schemaLocation", "$projectDir/schemas")
}

// Os esquemas exportados pelo Room viram assets da build de DEBUG (só ela),
// para o MigrationTestHelper dos testes (Robolectric usa os assets da
// variante) criar o banco v1 e migrar até a versão atual. A release não leva.
android.sourceSets.getByName("debug").assets.srcDir("$projectDir/schemas")

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.navigation.compose)

    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material.icons.core)
    debugImplementation(libs.androidx.compose.ui.tooling)

    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    ksp(libs.androidx.room.compiler)

    implementation(libs.kotlinx.serialization.json)
    implementation(libs.kotlinx.coroutines.android)

    // Leitor de QR do Google Play Services: a câmera roda no app do Google,
    // então a Caderneta não precisa pedir permissão de câmera.
    implementation(libs.play.services.code.scanner)

    // Sincronização em segundo plano (sync/SyncScheduler.kt).
    implementation(libs.androidx.work.runtime.ktx)

    // Trava da estante (ui/shelf/ShelfLock.kt). O BiometricPrompt precisa de
    // uma FragmentActivity, por isso o fragment-ktx.
    implementation(libs.androidx.biometric)
    implementation(libs.androidx.fragment.ktx)

    testImplementation(libs.junit)
    testImplementation(libs.robolectric)
    testImplementation(libs.androidx.test.core)
    testImplementation(libs.androidx.room.testing)
    testImplementation(libs.kotlinx.coroutines.test)
}
