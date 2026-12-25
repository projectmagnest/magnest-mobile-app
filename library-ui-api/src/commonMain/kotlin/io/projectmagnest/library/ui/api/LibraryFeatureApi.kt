package io.projectmagnest.library.ui.api

import io.projectmagnest.featureapi.FeatureApi

/**
 * Navigation contract of the library feature. `:library-ui` implements it; the host and sibling
 * features reference only this contract and [LibraryRoutes] — never the feature's UI or domain code.
 */
interface LibraryFeatureApi : FeatureApi
