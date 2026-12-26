package io.projectmagnest.trash.ui.api

import io.projectmagnest.featureapi.FeatureApi

/**
 * Navigation contract of the trash feature. `:trash-ui` implements it; the host and sibling
 * features reference only this contract and [TrashRoutes] — never the feature's UI or domain code.
 */
interface TrashFeatureApi : FeatureApi
