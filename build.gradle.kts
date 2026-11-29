plugins {
    id("com.android.application") version "8.13.2" apply false
    id("org.jetbrains.kotlin.android") version "2.2.21" apply false
    id("org.jetbrains.kotlin.plugin.compose") version "2.2.21" apply false
    id("org.jetbrains.kotlin.plugin.serialization") version "2.2.21" apply false
}

// Same setup as AshdodTV. OneDrive locks files inside build folders while it syncs them, which makes Gradle
// fail with "Unable to delete directory …". When the project lives inside a OneDrive folder, put all build
// output in a local folder OneDrive doesn't sync: %LOCALAPPDATA%\GradleBuilds\<project>. Elsewhere nothing changes.
val oneDriveRoots = listOf("OneDrive", "OneDriveConsumer", "OneDriveCommercial")
    .mapNotNull { System.getenv(it)?.takeIf(String::isNotBlank) }
    .map { File(it).absoluteFile }
val insideOneDrive = oneDriveRoots.any { root ->
    rootDir.absolutePath.equals(root.path, ignoreCase = true) ||
        rootDir.absolutePath.startsWith(root.path + File.separator, ignoreCase = true)
}
if (insideOneDrive) {
    val localBuildRoot = File(System.getenv("LOCALAPPDATA") ?: System.getProperty("java.io.tmpdir"), "GradleBuilds/${rootProject.name}")
    allprojects {
        val dirName = if (this == rootProject) "root" else path.removePrefix(":").replace(':', '/')
        layout.buildDirectory.set(File(localBuildRoot, dirName))
    }
    logger.lifecycle("Project is inside OneDrive: build output goes to $localBuildRoot")
}
