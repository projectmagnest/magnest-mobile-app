package io.projectmagnest.featureapi

import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import kotlin.test.AfterTest
import kotlin.test.assertEquals
import kotlin.test.assertSame
import kotlin.test.Test

class FeaturesHolderTest {

    private class FirstFeature : FeatureApi {
        override fun registerGraph(navGraphBuilder: NavGraphBuilder, navController: NavHostController) = Unit
    }

    private class SecondFeature : FeatureApi {
        override fun registerGraph(navGraphBuilder: NavGraphBuilder, navController: NavHostController) = Unit
    }

    @AfterTest
    fun tearDown() = FeaturesHolder.clear()

    @Test
    fun `features come back in registration order`() {
        val first = FirstFeature().also { it.addToRegistry() }
        val second = SecondFeature().also { it.addToRegistry() }

        assertEquals(listOf(first, second), FeaturesHolder.features())
    }

    @Test
    fun `two features of one runtime class are both kept`() {
        // What R8 does to small classes in a release build: different features end up in one merged class.
        val first = FirstFeature().also { it.addToRegistry() }
        val second = FirstFeature().also { it.addToRegistry() }

        assertEquals(listOf<FeatureApi>(first, second), FeaturesHolder.features())
    }

    @Test
    fun `registering the same instance twice keeps one entry`() {
        val feature = FirstFeature()
        feature.addToRegistry()
        feature.addToRegistry()

        assertSame(feature, FeaturesHolder.features().single())
    }
}
