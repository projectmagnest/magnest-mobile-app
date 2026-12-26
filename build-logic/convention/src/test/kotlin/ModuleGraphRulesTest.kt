import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ModuleGraphRulesTest {

    private val all = setOf(
        ":androidApp", ":shared", ":lib-common", ":feature-api", ":lib-ui", ":core-testing",
        ":home-ui-api", ":home-ui", ":home",
        ":orders-ui-api", ":orders-ui", ":orders",
        ":engineering-ui-api", ":engineering-ui",
        ":network", ":auth", ":input-api", ":input",
    )

    private fun check(from: String, vararg edges: Pair<String, String>): List<String> =
        ModuleGraphRules.violations(from, edges.map { ModuleGraphRules.Edge(it.first, it.second) }, all)

    private fun assertRule(rule: String, problems: List<String>) {
        assertEquals("expected one violation, got $problems", 1, problems.size)
        assertTrue("expected $rule, got ${problems.single()}", problems.single().startsWith("$rule:"))
    }

    @Test
    fun `classifies by MOD-20 names`() {
        fun kind(path: String) = ModuleGraphRules.classify(path, all).kind
        assertEquals(ModuleGraphRules.Kind.ANDROID_HOST, kind(":androidApp"))
        assertEquals(ModuleGraphRules.Kind.SHARED_HOST, kind(":shared"))
        assertEquals(ModuleGraphRules.Kind.KERNEL, kind(":lib-ui"))
        assertEquals(ModuleGraphRules.Kind.TEST_KIT, kind(":core-testing"))
        assertEquals(ModuleGraphRules.Kind.FEATURE_CONTRACT, kind(":home-ui-api"))
        assertEquals(ModuleGraphRules.Kind.FEATURE_UI, kind(":home-ui"))
        assertEquals(ModuleGraphRules.Kind.FEATURE_DOMAIN, kind(":home"))
        // A contract-only leaf and a module without a UI sibling are infra, not features.
        assertEquals(ModuleGraphRules.Kind.INFRA, kind(":input-api"))
        assertEquals(ModuleGraphRules.Kind.INFRA, kind(":network"))
    }

    @Test
    fun `the shipped graph is legal`() {
        assertEquals(emptyList<String>(), check(":lib-ui", "commonMainApi" to ":lib-common", "commonMainApi" to ":feature-api"))
        assertEquals(emptyList<String>(), check(":feature-api", "commonMainApi" to ":lib-common"))
        assertEquals(emptyList<String>(), check(":core-testing", "commonMainApi" to ":lib-common"))
        assertEquals(emptyList<String>(), check(":home-ui-api", "commonMainApi" to ":feature-api"))
        assertEquals(
            emptyList<String>(),
            check(
                ":home-ui",
                "commonMainImplementation" to ":lib-ui",
                "commonMainImplementation" to ":home-ui-api",
                "commonMainImplementation" to ":home",
                "commonTestImplementation" to ":core-testing",
            ),
        )
        assertEquals(emptyList<String>(), check(":home", "commonMainImplementation" to ":lib-common", "commonMainImplementation" to ":network"))
        assertEquals(emptyList<String>(), check(":engineering-ui", "commonMainImplementation" to ":input"))
        assertEquals(emptyList<String>(), check(":auth", "commonMainApi" to ":network", "commonMainImplementation" to ":lib-common"))
        assertEquals(emptyList<String>(), check(":input", "commonMainApi" to ":input-api", "commonMainImplementation" to ":lib-ui"))
        assertEquals(
            emptyList<String>(),
            check(
                ":shared",
                "commonMainImplementation" to ":home-ui",
                "commonMainImplementation" to ":orders-ui",
                "androidMainImplementation" to ":input",
            ),
        )
        assertEquals(
            emptyList<String>(),
            check(":androidApp", "implementation" to ":shared", "debugImplementation" to ":input"),
        )
    }

    @Test
    fun `nothing depends on the Android host`() {
        assertRule("MOD-01", check(":home-ui", "commonMainImplementation" to ":androidApp"))
        assertRule("MOD-01", check(":home-ui", "commonTestImplementation" to ":androidApp"))
        assertRule("MOD-01", check(":shared", "androidMainImplementation" to ":androidApp"))
    }

    @Test
    fun `only the Android host depends on the shared host`() {
        assertRule("MOD-01", check(":home-ui", "commonMainImplementation" to ":shared"))
        assertRule("MOD-01", check(":home", "iosMainImplementation" to ":shared"))
        assertRule("MOD-01", check(":lib-common", "commonTestImplementation" to ":shared"))
        assertRule("MOD-01", check(":network", "androidMainImplementation" to ":shared"))
    }

    @Test
    fun `platform source sets follow the same rules as commonMain`() {
        assertRule("MOD-11", check(":orders-ui", "iosMainImplementation" to ":home-ui"))
        assertRule("MOD-01", check(":lib-common", "androidMainApi" to ":network"))
        assertRule("MOD-07", check(":home", "iosMainImplementation" to ":core-testing"))
    }

    @Test
    fun `kernel depends only on lower kernel modules`() {
        assertRule("MOD-01", check(":lib-common", "commonMainImplementation" to ":home"))
        assertRule("MOD-01", check(":lib-common", "commonMainImplementation" to ":network"))
        assertRule("MOD-01", check(":lib-common", "commonMainImplementation" to ":lib-ui"))
    }

    @Test
    fun `features never depend on another feature`() {
        assertRule("MOD-11", check(":orders-ui", "commonMainImplementation" to ":home"))
        assertRule("MOD-11", check(":orders-ui", "commonMainImplementation" to ":home-ui-api"))
        assertRule("MOD-11", check(":orders-ui", "commonTestImplementation" to ":home-ui"))
        assertRule("MOD-19", check(":orders", "commonMainImplementation" to ":home"))
    }

    @Test
    fun `domain never sees UI`() {
        assertRule("MOD-01", check(":home", "commonMainImplementation" to ":home-ui-api"))
        assertRule("MOD-10", check(":home", "commonMainImplementation" to ":lib-ui"))
    }

    @Test
    fun `contract depends on feature-api only`() {
        assertRule("MOD-09", check(":home-ui-api", "commonMainImplementation" to ":lib-ui"))
        assertRule("MOD-09", check(":home-ui-api", "commonMainImplementation" to ":network"))
    }

    @Test
    fun `test kit stays on test classpaths`() {
        assertRule("MOD-07", check(":home", "commonMainImplementation" to ":core-testing"))
        assertRule("MOD-07", check(":core-testing", "commonMainApi" to ":network"))
    }

    @Test
    fun `infra never depends on features`() {
        assertRule("MOD-01", check(":network", "commonMainImplementation" to ":home"))
    }

    @Test
    fun `edges round-trip through their encoded form`() {
        val edge = ModuleGraphRules.Edge("commonTestImplementation", ":core-testing")
        assertEquals(edge, ModuleGraphRules.Edge.decode(edge.encode()))
        assertTrue(edge.isTest)
        assertTrue(ModuleGraphRules.Edge("androidHostTestImplementation", ":x").isTest)
        assertTrue(ModuleGraphRules.Edge("testDebugImplementation", ":x").isTest)
        assertTrue(!ModuleGraphRules.Edge("debugImplementation", ":x").isTest)
        assertTrue(!ModuleGraphRules.Edge("iosMainImplementation", ":x").isTest)
    }

    @Test
    fun `a module that works without the UI reaches no Compose`() {
        assertRule("KMP-03", check(":network", "commonMainImplementation" to ":lib-ui"))
        assertRule("KMP-03", check(":auth", "commonMainApi" to ":feature-api"))
        assertRule("KMP-03", check(":connectivity", "commonMainImplementation" to ":lib-ui"))
        assertRule("KMP-03", check(":files", "commonMainImplementation" to ":images"))
        assertRule("KMP-03", check(":local-images", "commonMainImplementation" to ":lib-ui"))
        assertRule("KMP-03", check(":upload-queue", "commonMainImplementation" to ":images"))
        assertRule("KMP-03", check(":content", "commonMainImplementation" to ":images"))
        assertRule("KMP-03", ModuleGraphRules.libraryViolations(":api-client", listOf("org.jetbrains.compose.runtime")))
        assertRule("KMP-03", ModuleGraphRules.libraryViolations(":server", listOf("org.jetbrains.compose.runtime")))
        // Indirectly too: another infra module may use Compose.
        assertRule("KMP-03", check(":auth", "commonMainImplementation" to ":input"))
        assertRule("KMP-03", ModuleGraphRules.libraryViolations(":network", listOf("io.ktor", "org.jetbrains.compose.runtime")))
        assertEquals(emptyList<String>(), ModuleGraphRules.libraryViolations(":input", listOf("org.jetbrains.compose.runtime")))
        assertEquals(emptyList<String>(), ModuleGraphRules.libraryViolations(":auth", listOf("io.ktor", "org.jetbrains.composed")))
    }
}
