import java.util.Properties

plugins { id("com.android.application") }

val signing = Properties().apply {
    val file = rootProject.file("../private/release.properties")
    if (file.exists()) file.inputStream().use { load(it) }
}

android {
    // The same as MiHub, so that both share the parts of a page.
    namespace = "dev.ale.mihub.coloros"
    compileSdk = 37
    compileSdkMinor = 0
    buildToolsVersion = "37.0.0"

    defaultConfig {
        applicationId = "dev.ale.mihub.recorder"
        minSdk = 31
        targetSdk = 36
        versionCode = 7
        versionName = "0.1.6"
    }
    signingConfigs {
        if (signing.containsKey("file")) create("release") {
            storeFile = rootProject.file("../private/" + signing.getProperty("file"))
            storePassword = signing.getProperty("password")
            keyAlias = signing.getProperty("alias")
            keyPassword = signing.getProperty("password")
        }
    }
    buildTypes {
        release {
            isMinifyEnabled = false
            signingConfig = signingConfigs.findByName("release")
        }
    }
    buildFeatures.buildConfig = true
    sourceSets["main"].res.srcDir("../app/src/main/res")
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_21
        targetCompatibility = JavaVersion.VERSION_21
    }
    dependenciesInfo.includeInApk = false
}

/** Takes from MiHub how pages look, and the languages of earbuds it already knows. */
abstract class Share : DefaultTask() {
    @get:InputFiles @get:PathSensitive(PathSensitivity.RELATIVE) abstract val sources: ConfigurableFileCollection
    @get:OutputDirectory abstract val out: DirectoryProperty
    @get:Inject abstract val files: FileSystemOperations

    @TaskAction fun run() { files.sync { from(sources); into(out) } }
}

val share = tasks.register<Share>("shareFromMiHub") {
    sources.from(fileTree("../app/src/main/java") {
        include("dev/ale/mihub/coloros/ui/Kit.java", "dev/ale/mihub/coloros/ui/Smooth.java", "dev/ale/mihub/coloros/buds/*.java")
    }.asFileTree)
}
androidComponents.onVariants { it.sources.java?.addGeneratedSourceDirectory(share, Share::out) }

dependencies { testImplementation("junit:junit:4.13.2") }
