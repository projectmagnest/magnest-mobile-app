package io.projectmagnest.libui.ui.preview

import androidx.compose.ui.tooling.preview.Preview

/**
 * Full-screen preview at the **reference device** — the smallest screen the design targets
 * (`REFERENCE_DEVICE_DP` = 360x640). Previews at a large default size hide exactly the
 * overflow and wrapping the smallest device shows. Wrap the previewed content in the theme.
 */
@Preview(name = "Reference device", showBackground = true, widthDp = 360, heightDp = 640)
annotation class ReferenceDevicePreview

/** Component preview at the reference device's width; the height wraps the content. */
@Preview(name = "Reference width", showBackground = true, widthDp = 360)
annotation class ReferenceWidthPreview
