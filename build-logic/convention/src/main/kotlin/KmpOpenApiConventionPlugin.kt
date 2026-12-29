import org.gradle.api.DefaultTask
import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.api.file.ConfigurableFileCollection
import org.gradle.api.file.DirectoryProperty
import org.gradle.api.file.FileSystemOperations
import org.gradle.api.file.RegularFileProperty
import org.gradle.api.provider.ListProperty
import org.gradle.api.provider.MapProperty
import org.gradle.api.provider.Property
import org.gradle.api.tasks.CacheableTask
import org.gradle.api.tasks.Classpath
import org.gradle.api.tasks.Input
import org.gradle.api.tasks.InputFile
import org.gradle.api.tasks.OutputDirectory
import org.gradle.api.tasks.PathSensitive
import org.gradle.api.tasks.PathSensitivity
import org.gradle.api.tasks.TaskAction
import org.gradle.kotlin.dsl.configure
import org.gradle.kotlin.dsl.create
import org.gradle.kotlin.dsl.register
import org.gradle.process.ExecOperations
import org.jetbrains.kotlin.gradle.dsl.KotlinMultiplatformExtension
import javax.inject.Inject

/** What [KmpOpenApiConventionPlugin] generates. */
interface OpenApiClientExtension {
    val description: RegularFileProperty
    val packageName: Property<String>

    /** Tags of the description, in PascalCase. Models are generated for all of it. */
    val apis: ListProperty<String>

    /**
     * Fields the description calls required but servers this app still works with do not send, by schema. They become optional in the
     * generated code only; the description stays as it was published.
     */
    val optionalFields: MapProperty<String, List<String>>
}

/**
 * `projectmagnest.kmp.openapi` — a multiplatform Ktor client from an OpenAPI description, generated before compiling and never
 * committed.
 *
 * It runs OpenAPI Generator's command line tool, because its Gradle plugin is not published for the version in the catalog.
 */
class KmpOpenApiConventionPlugin : Plugin<Project> {
    override fun apply(target: Project) = with(target) {
        requireKmpLibrary("projectmagnest.kmp.openapi")
        val extension = extensions.create<OpenApiClientExtension>("openApiClient")
        // The tool is one self-contained jar.
        val tool = configurations.detachedConfiguration(dependencies.create(libs.findLibrary("openapi-generator-cli").get().get()))
            .apply { isTransitive = false }
        val generate = tasks.register<GenerateApiClientTask>("generateApiClient") {
            group = "build"
            description = "Generates the API client from the OpenAPI description."
            generator.from(tool)
            openApi.set(extension.description)
            packageName.set(extension.packageName)
            apis.set(extension.apis)
            optionalFields.set(extension.optionalFields)
            output.set(layout.buildDirectory.dir("generated/openapi/kotlin"))
        }
        extensions.configure<KotlinMultiplatformExtension> {
            sourceSets.getByName("commonMain").kotlin.srcDir(generate.map { it.output })
        }
    }
}

@CacheableTask
abstract class GenerateApiClientTask : DefaultTask() {

    @get:Classpath
    abstract val generator: ConfigurableFileCollection

    @get:InputFile
    @get:PathSensitive(PathSensitivity.NONE)
    abstract val openApi: RegularFileProperty

    @get:Input
    abstract val packageName: Property<String>

    @get:Input
    abstract val apis: ListProperty<String>

    @get:Input
    abstract val optionalFields: MapProperty<String, List<String>>

    /**
     * Only the Kotlin sources. The Android plugin also looks for `baselineProfiles` next to a source folder; the output must not
     * contain that place, or Gradle fails the release build for a missing task dependency.
     */
    @get:OutputDirectory
    abstract val output: DirectoryProperty

    @get:Inject
    abstract val exec: ExecOperations

    @get:Inject
    abstract val files: FileSystemOperations

    @TaskAction
    fun generate() {
        // The generator only adds files: an API that was removed would stay.
        files.delete { delete(temporaryDir) }
        val description = temporaryDir.resolveSibling("$name-description.yaml")
        description.writeText(withOptionalFields(openApi.get().asFile.readText(), optionalFields.get()))
        val options = listOf(
            "packageName=${packageName.get()}",
            "dateLibrary=kotlinx-datetime", // generates kotlin.time.Instant, no extra library
            "enumPropertyNaming=UPPERCASE",
            "enumUnknownDefaultCase=true", // a newer server may send values this app does not know
            "omitGradleWrapper=true",
        )
        val parts = listOf(
            "apis=${apis.get().joinToString(":")}",
            "models",
            "supportingFiles",
            "apiTests=false",
            "modelTests=false",
            "apiDocs=false",
            "modelDocs=false",
        )
        exec.javaexec {
            classpath = generator
            mainClass.set("org.openapitools.codegen.OpenAPIGenerator")
            // Errors only: the tool lists every file it writes.
            jvmArgs("-Dorg.slf4j.simpleLogger.defaultLogLevel=error", "-Dlog.level=error")
            args(
                "generate",
                "--generator-name", "kotlin",
                "--library", "multiplatform",
                "--input-spec", description.path,
                "--output", temporaryDir.path,
                "--additional-properties", options.joinToString(","),
                "--global-property", parts.joinToString(","),
            )
        }
        // The tool writes a whole Gradle project; only its sources are used.
        files.sync {
            from(temporaryDir.resolve("src/commonMain/kotlin"))
            into(output)
        }
    }
}
