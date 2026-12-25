package io.projectmagnest.settings.ui.api

import io.projectmagnest.featureapi.FeatureApi

/**
 * Navigation contract of the settings feature. `:settings-ui` implements it; the host and sibling
 * features reference only this contract and [SettingsRoutes] — never the feature's UI or domain code.
 */
interface SettingsFeatureApi : FeatureApi
