package io.projectmagnest.collections.ui.api

import io.projectmagnest.featureapi.FeatureApi

/**
 * Navigation contract of the collections feature. `:collections-ui` implements it; the host and sibling
 * features reference only this contract and [CollectionsRoutes] — never the feature's UI or domain code.
 */
interface CollectionsFeatureApi : FeatureApi
