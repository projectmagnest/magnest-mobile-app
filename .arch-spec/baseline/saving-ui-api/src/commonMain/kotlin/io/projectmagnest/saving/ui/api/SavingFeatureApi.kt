package io.projectmagnest.saving.ui.api

import io.projectmagnest.featureapi.FeatureApi

/**
 * Navigation contract of the saving feature. `:saving-ui` implements it; the host and sibling
 * features reference only this contract and [SavingRoutes] — never the feature's UI or domain code.
 */
interface SavingFeatureApi : FeatureApi
