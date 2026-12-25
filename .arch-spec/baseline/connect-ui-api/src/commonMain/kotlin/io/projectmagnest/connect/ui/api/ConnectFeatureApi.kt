package io.projectmagnest.connect.ui.api

import io.projectmagnest.featureapi.FeatureApi

/**
 * Navigation contract of the connect feature. `:connect-ui` implements it; the host and sibling
 * features reference only this contract and [ConnectRoutes] — never the feature's UI or domain code.
 */
interface ConnectFeatureApi : FeatureApi
