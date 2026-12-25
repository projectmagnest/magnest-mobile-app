package io.projectmagnest.home.ui.api

import io.projectmagnest.featureapi.FeatureApi

/**
 * Navigation contract of the home feature. `:home-ui` implements it; the host and sibling
 * features reference only this contract and [HomeRoutes] — never the feature's UI or domain code.
 */
interface HomeFeatureApi : FeatureApi
