import groovy.json.JsonSlurper
import org.gradle.api.file.DirectoryProperty
import javax.xml.stream.XMLOutputFactory

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.compose.compiler)
}

val stableVersion = providers.gradleProperty("workoutVersionName").get()
val stableComponent = "(0|[1-9][0-9]*)"
require(stableVersion.matches(Regex("$stableComponent\\.$stableComponent\\.$stableComponent"))) {
    "workoutVersionName must be a stable MAJOR.MINOR.PATCH"
}
val buildCode = providers.gradleProperty("workoutVersionCode").get().toIntOrNull()
    ?: error("workoutVersionCode must be an integer")
require(buildCode in 2..2_100_000_000) { "workoutVersionCode outside supported range" }

android {
    namespace = "dev.saviola.personalworkout"
    compileSdk = 36
    // Signing is opt-in so ordinary development builds never need the release key.
    providers.environmentVariable("WORKOUT_SIGNING_DIR").orNull?.let { directory ->
        val credentials = file(directory)
        val keystore = credentials.resolve("release.p12")
        val passwordFile = credentials.resolve("keystore.password")
        require(keystore.isFile && passwordFile.isFile) {
            "WORKOUT_SIGNING_DIR must contain release.p12 and keystore.password"
        }
        val password = passwordFile.readText().trimEnd('\r', '\n')
        require(password.isNotEmpty()) { "Empty release signing password" }
        buildTypes.getByName("release").signingConfig = signingConfigs.create("workoutRelease") {
            storeFile = keystore
            storeType = "PKCS12"
            storePassword = password
            keyAlias = "workout-release"
            keyPassword = password
        }
    }
    defaultConfig {
        applicationId = "dev.saviola.personalworkout"
        minSdk = 26
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        targetSdk = 36
        versionCode = buildCode
        versionName = stableVersion
    }
    buildTypes.getByName("debug").versionNameSuffix = "-dev"
    buildFeatures {
        compose = true
        buildConfig = true
    }
    testOptions.unitTests.isIncludeAndroidResources = true
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

kotlin { jvmToolchain(17) }

// Only explicitly reviewed submissions are packaged.
abstract class GenerateProgramResources : DefaultTask() {
    @get:InputDirectory @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val source: DirectoryProperty
    @get:OutputDirectory abstract val output: DirectoryProperty

    @TaskAction fun generate() {
        val folder = source.get().asFile
        val destination = output.get().asFile
        destination.deleteRecursively()
        val program = JsonSlurper().parse(folder.resolve("program.json")) as Map<*, *>
        val exercises = program["exercises"] as List<*>
        val translations = mutableMapOf<String, Map<*, *>>()
        translations["program_${folder.name}"] = program["name"] as Map<*, *>
        for (item in exercises) {
            val exercise = item as Map<*, *>
            val key = exercise["id"] as String
            require(key.matches(Regex("[a-z][a-z0-9_]*")))
            translations[key] = exercise["name"] as Map<*, *>
            translations["${key}_cue"] = exercise["description"] as Map<*, *>
            require(exercise["image"] == "images/$key.jpeg")
            val image = folder.resolve("images/$key.jpeg")
            require(image.isFile) { "Missing program artwork: $image" }
            image.copyTo(destination.resolve("drawable-nodpi/exercise_$key.jpg"))
        }
        for ((language, directory) in mapOf("en" to "values", "uk" to "values-uk")) {
            val file = destination.resolve("$directory/${folder.name}.xml")
            file.parentFile.mkdirs()
            file.writer().use { writer ->
                val xml = XMLOutputFactory.newFactory().createXMLStreamWriter(writer)
                xml.writeStartElement("resources")
                for ((key, text) in translations) {
                    xml.writeStartElement("string")
                    xml.writeAttribute("name", key)
                    xml.writeCharacters((text[language] as String).replace("'", "\\'"))
                    xml.writeEndElement()
                }
                xml.writeEndElement()
                xml.close()
            }
        }
    }
}

val reviewedPrograms = listOf("morning_low_impact", "dumbbell_home")
androidComponents.onVariants { variant ->
    for (id in reviewedPrograms) {
        val resources = tasks.register<GenerateProgramResources>("generate_${variant.name}_${id}_resources") {
            source.set(rootProject.layout.projectDirectory.dir("programs/$id"))
        }
        variant.sources.res?.addGeneratedSourceDirectory(resources, GenerateProgramResources::output)
    }
    val manifest = variant.artifacts.get(com.android.build.api.artifact.SingleArtifact.MERGED_MANIFEST)
    val testName = "test${variant.name.replaceFirstChar(Char::uppercaseChar)}UnitTest"
    tasks.withType<Test>().matching { it.name == testName }.configureEach {
        testLogging.exceptionFormat = org.gradle.api.tasks.testing.logging.TestExceptionFormat.FULL
        inputs.file(manifest)
        doFirst { systemProperty("workout.appManifest", manifest.get().asFile.absolutePath) }
    }
}

dependencies {
    androidTestImplementation(libs.animation.gif)
    androidTestImplementation(libs.animation.webp)
    implementation(project(":domain"))
    implementation(project(":data"))
    implementation(project(":core:designsystem"))
    implementation(libs.appcompat)
    implementation(libs.lifecycle.compose)
    implementation(platform(libs.compose.bom))
    implementation(libs.activity.compose)
    implementation(libs.compose.material3)
    testImplementation(libs.junit)
    testImplementation(libs.compose.ui.test)
    testImplementation(libs.robolectric)
    androidTestImplementation(libs.android.test.runner)
    androidTestImplementation(platform(libs.compose.bom))
    androidTestImplementation(libs.compose.ui.test)
}
