package io.projectmagnest.item.ui.api

import io.projectmagnest.featureapi.FeatureApi

/**
 * Navigation contract of the item feature. `:item-ui` implements it; the host and sibling
 * features reference only this contract and [ItemRoutes] — never the feature's UI or domain code.
 */
interface ItemFeatureApi : FeatureApi
