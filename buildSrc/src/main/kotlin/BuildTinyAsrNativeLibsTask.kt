import java.io.File
import java.util.Properties
import javax.inject.Inject
import org.gradle.api.DefaultTask
import org.gradle.api.GradleException
import org.gradle.api.file.ConfigurableFileCollection
import org.gradle.api.file.DirectoryProperty
import org.gradle.api.file.RegularFileProperty
import org.gradle.api.provider.ListProperty
import org.gradle.api.provider.Property
import org.gradle.api.tasks.Input
import org.gradle.api.tasks.InputFiles
import org.gradle.api.tasks.Internal
import org.gradle.api.tasks.Optional
import org.gradle.api.tasks.OutputDirectory
import org.gradle.api.tasks.PathSensitive
import org.gradle.api.tasks.PathSensitivity
import org.gradle.api.tasks.TaskAction
import org.gradle.process.ExecOperations

/**
 * Cross-compiles the `tinyasr` Rust crate as a dynamic library (`libtinyasr.so`) for the
 * configured Android ABIs using Cargo and the Android NDK LLVM toolchain, placing each
 * library into `<outputJniLibsDir>/<abi>/libtinyasr.so` for automatic APK packaging.
 */
abstract class BuildTinyAsrNativeLibsTask : DefaultTask() {

  @get:Inject
  abstract val execOperations: ExecOperations

  @get:Internal
  abstract val manifestDir: DirectoryProperty

  @get:Internal
  abstract val cargoTargetDir: DirectoryProperty

  @get:InputFiles
  @get:PathSensitive(PathSensitivity.RELATIVE)
  abstract val rustSources: ConfigurableFileCollection

  @get:Input
  abstract val abis: ListProperty<String>

  @get:Input
  abstract val apiLevel: Property<Int>

  @get:Input
  abstract val releaseProfile: Property<Boolean>

  @get:Optional
  @get:Internal
  abstract val sdkDirectory: DirectoryProperty

  @get:Optional
  @get:Internal
  abstract val localPropertiesFile: RegularFileProperty

  @get:Optional
  @get:Internal
  abstract val ndkDirOverride: Property<String>

  @get:Optional
  @get:Internal
  abstract val envAndroidNdkHome: Property<String>

  @get:Optional
  @get:Internal
  abstract val envAndroidNdkRoot: Property<String>

  @get:Optional
  @get:Internal
  abstract val envNdkHome: Property<String>

  @get:Optional
  @get:Internal
  abstract val cargoOverride: Property<String>

  @get:Optional
  @get:Internal
  abstract val envCargo: Property<String>

  @get:OutputDirectory
  abstract val outputJniLibsDir: DirectoryProperty

  @TaskAction
  fun buildNativeLibs() {
    val crateDir = manifestDir.get().asFile
    val manifestFile = File(crateDir, "Cargo.toml")
    if (!manifestFile.isFile) {
      throw GradleException("tinyasr Cargo.toml not found at: ${manifestFile.absolutePath}")
    }

    val ndkDir = resolveNdkDirectory()
    val isWindows = System.getProperty("os.name").orEmpty().lowercase().contains("win")
    val prebuiltBinDir = resolveNdkToolchainBin(ndkDir, isWindows)
    val cargoBin = resolveCargoExecutable(isWindows)
    val cargoBinDir = File(cargoBin).parentFile?.takeIf(File::isDirectory)
    val targetDir = cargoTargetDir.get().asFile
    val minApi = apiLevel.get()
    val isRelease = releaseProfile.get()
    val profileDir = if (isRelease) "release" else "debug"

    val requestedAbis = abis.get()
    if (requestedAbis.isEmpty()) {
      throw GradleException("No Android ABIs configured for tinyasr build.")
    }

    val arExe = File(prebuiltBinDir, if (isWindows) "llvm-ar.exe" else "llvm-ar")
    if (!arExe.isFile) {
      throw GradleException("NDK llvm-ar not found at: ${arExe.absolutePath}")
    }

    val outputDir = outputJniLibsDir.get().asFile
    outputDir.deleteRecursively()
    outputDir.mkdirs()

    for (abi in requestedAbis) {
      val spec = ABI_SPECS[abi]
        ?: throw GradleException(
          "Unsupported Android ABI '$abi' for tinyasr. Supported ABIs: ${ABI_SPECS.keys.joinToString(", ")}"
        )

      val linkerName = "${spec.clangPrefix}${minApi}-clang${if (isWindows) ".cmd" else ""}"
      val linkerFile = File(prebuiltBinDir, linkerName)
      if (!linkerFile.isFile) {
        throw GradleException(
          "NDK Clang linker not found for ABI '$abi' (API $minApi) at: ${linkerFile.absolutePath}"
        )
      }

      val envTriple = spec.rustTriple.uppercase().replace('-', '_')
      val args = mutableListOf(
        cargoBin,
        "build",
        "--manifest-path",
        manifestFile.absolutePath,
        "--target",
        spec.rustTriple,
        "--features",
        "std,c-api",
      )
      if (isRelease) {
        args.add("--release")
      }

      logger.lifecycle("Building libtinyasr.so for $abi (${spec.rustTriple}, $profileDir)...")

      val result = execOperations.exec {
        workingDir = crateDir
        commandLine(args)
        if (cargoBinDir != null) {
          val pathKey = environment.keys.firstOrNull { it.equals("PATH", ignoreCase = true) } ?: "PATH"
          val existingPath = environment[pathKey]?.toString().orEmpty()
          val updatedPath = if (existingPath.isEmpty()) {
            cargoBinDir.absolutePath
          } else {
            "${cargoBinDir.absolutePath}${File.pathSeparator}$existingPath"
          }
          environment(pathKey, updatedPath)
        }
        environment("CARGO_TARGET_DIR", targetDir.absolutePath)
        environment("CARGO_TARGET_${envTriple}_LINKER", linkerFile.absolutePath)
        environment("CARGO_TARGET_${envTriple}_AR", arExe.absolutePath)
        isIgnoreExitValue = true
      }

      if (result.exitValue != 0) {
        throw GradleException(
          "Failed to build tinyasr for $abi (${spec.rustTriple}) with exit code ${result.exitValue}. " +
            "Ensure Rust >= 1.85 and Android targets are installed:\n" +
            "  rustup target add armv7-linux-androideabi aarch64-linux-android i686-linux-android x86_64-linux-android"
        )
      }

      val builtLib = File(targetDir, "${spec.rustTriple}/$profileDir/libtinyasr.so")
      if (!builtLib.isFile) {
        throw GradleException("Expected compiled shared library not found at: ${builtLib.absolutePath}")
      }

      val abiOutDir = File(outputDir, spec.abi).apply { mkdirs() }
      builtLib.copyTo(File(abiOutDir, "libtinyasr.so"), overwrite = true)
    }
  }

  private fun resolveNdkDirectory(): File {
    val candidates = mutableListOf<File>()

    listOf(
      ndkDirOverride.orNull,
      envAndroidNdkHome.orNull,
      envAndroidNdkRoot.orNull,
      envNdkHome.orNull,
    ).filterNotNull().map(String::trim).filter(String::isNotEmpty).forEach {
      candidates.add(File(it))
    }

    val localPropsFile = localPropertiesFile.orNull?.asFile
    if (localPropsFile != null && localPropsFile.isFile) {
      val props = Properties()
      localPropsFile.inputStream().use { props.load(it) }
      props.getProperty("ndk.dir")?.trim()?.takeIf(String::isNotEmpty)?.let {
        candidates.add(File(it))
      }
    }

    candidates.firstOrNull(::isValidNdkDir)?.let { return it }

    val sdkDir = sdkDirectory.orNull?.asFile
    if (sdkDir != null && sdkDir.isDirectory) {
      val ndkRoot = File(sdkDir, "ndk")
      if (ndkRoot.isDirectory) {
        val installed = ndkRoot.listFiles()
          ?.filter(::isValidNdkDir)
          ?.sortedWith { a, b -> compareNdkVersions(b.name, a.name) }
          .orEmpty()
        installed.firstOrNull()?.let { return it }
      }
      val legacyBundle = File(sdkDir, "ndk-bundle")
      if (isValidNdkDir(legacyBundle)) {
        return legacyBundle
      }
    }

    throw GradleException(
      "Android NDK not found. Install NDK via Android Studio SDK Manager (or `sdkmanager \"ndk;28.2.13676358\"`), " +
        "or set ANDROID_NDK_HOME / -Ptinyasr.ndkDir=<path>."
    )
  }

  private fun isValidNdkDir(dir: File): Boolean =
    dir.isDirectory && File(dir, "toolchains/llvm/prebuilt").isDirectory

  private fun resolveNdkToolchainBin(ndkDir: File, isWindows: Boolean): File {
    val prebuiltRoot = File(ndkDir, "toolchains/llvm/prebuilt")
    val osName = System.getProperty("os.name").orEmpty().lowercase()
    val preferredTag = when {
      isWindows -> "windows-x86_64"
      osName.contains("mac") || osName.contains("darwin") -> "darwin-x86_64"
      else -> "linux-x86_64"
    }

    val preferredBin = File(prebuiltRoot, "$preferredTag/bin")
    if (preferredBin.isDirectory) {
      return preferredBin
    }

    val fallbackBin = prebuiltRoot.listFiles()
      ?.firstOrNull { it.isDirectory && File(it, "bin").isDirectory }
      ?.let { File(it, "bin") }

    return fallbackBin ?: throw GradleException(
      "NDK LLVM prebuilt toolchain bin directory not found under: ${prebuiltRoot.absolutePath}"
    )
  }

  private fun resolveCargoExecutable(isWindows: Boolean): String {
    val override = cargoOverride.orNull?.trim()?.takeIf(String::isNotEmpty)
    if (override != null) return override

    val fromEnv = envCargo.orNull?.trim()?.takeIf(String::isNotEmpty)
    if (fromEnv != null) return fromEnv

    val exeName = if (isWindows) "cargo.exe" else "cargo"
    val userHome = System.getProperty("user.home").orEmpty()
    if (userHome.isNotEmpty()) {
      val defaultCargo = File(userHome, ".cargo/bin/$exeName")
      if (defaultCargo.isFile) {
        return defaultCargo.absolutePath
      }
    }
    return exeName
  }

  private fun compareNdkVersions(a: String, b: String): Int {
    val (aBase, aPre) = splitVersion(a)
    val (bBase, bPre) = splitVersion(b)
    val aParts = aBase.split('.').map { it.toIntOrNull() ?: 0 }
    val bParts = bBase.split('.').map { it.toIntOrNull() ?: 0 }
    val maxLen = maxOf(aParts.size, bParts.size)
    for (i in 0 until maxLen) {
      val cmp = (aParts.getOrNull(i) ?: 0).compareTo(bParts.getOrNull(i) ?: 0)
      if (cmp != 0) return cmp
    }
    return when {
      aPre == null && bPre == null -> a.compareTo(b)
      aPre == null -> 1
      bPre == null -> -1
      else -> aPre.compareTo(bPre)
    }
  }

  private fun splitVersion(version: String): Pair<String, String?> {
    val idx = version.indexOf('-')
    return if (idx >= 0) {
      version.substring(0, idx) to version.substring(idx + 1)
    } else {
      version to null
    }
  }

  private data class AbiTargetSpec(
    val abi: String,
    val rustTriple: String,
    val clangPrefix: String,
  )

  private companion object {
    val ABI_SPECS = mapOf(
      "armeabi-v7a" to AbiTargetSpec("armeabi-v7a", "armv7-linux-androideabi", "armv7a-linux-androideabi"),
      "arm64-v8a" to AbiTargetSpec("arm64-v8a", "aarch64-linux-android", "aarch64-linux-android"),
      "x86" to AbiTargetSpec("x86", "i686-linux-android", "i686-linux-android"),
      "x86_64" to AbiTargetSpec("x86_64", "x86_64-linux-android", "x86_64-linux-android"),
    )
  }
}
