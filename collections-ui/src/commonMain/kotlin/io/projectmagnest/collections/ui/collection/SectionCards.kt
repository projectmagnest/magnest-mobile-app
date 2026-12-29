package io.projectmagnest.collections.ui.collection

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import io.projectmagnest.collectionsui.resources.Res
import io.projectmagnest.collectionsui.resources.collections_collection_empty_message
import io.projectmagnest.collectionsui.resources.collections_image_count
import io.projectmagnest.collectionsui.resources.collections_menu_offline
import io.projectmagnest.collectionsui.resources.collections_section_delete
import io.projectmagnest.collectionsui.resources.collections_section_open_menu
import io.projectmagnest.collectionsui.resources.collections_section_rename
import io.projectmagnest.collectionsui.resources.collections_images_failure_message
import io.projectmagnest.collectionsui.resources.collections_not_allowed
import io.projectmagnest.collectionsui.resources.collections_outside
import io.projectmagnest.collectionsui.resources.collections_outside_count
import io.projectmagnest.collectionsui.resources.collections_outside_none
import io.projectmagnest.collectionsui.resources.collections_retry
import io.projectmagnest.collectionsui.resources.collections_sections
import io.projectmagnest.collectionsui.resources.collections_sections_all
import io.projectmagnest.collectionsui.resources.collections_sections_failed
import io.projectmagnest.collectionsui.resources.collections_sections_fewer
import io.projectmagnest.images.ui.GridPart
import io.projectmagnest.images.ui.MagnestRemoteImage
import io.projectmagnest.libui.ui.compose.uikit.MagnestIcons
import io.projectmagnest.libui.ui.compose.uikit.MagnestLoader
import io.projectmagnest.libui.ui.compose.uikit.MagnestMenu
import io.projectmagnest.libui.ui.compose.uikit.MagnestMenuItem
import io.projectmagnest.libui.ui.theme.MagnestTheme
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/** So many rows of cards are there before "Show all" (CORE-SEC-1). */
private const val ROWS = 2

private const val CARD_IMAGE_RATIO = 4f / 3f

/** What can be done with the cards. */
internal class SectionActions(
    val onToggled: () -> Unit,
    val onRetry: () -> Unit,
    val onOpen: (id: String) -> Unit,
    val onRename: (id: String) -> Unit,
    val onDelete: (id: String) -> Unit,
)

/**
 * The cards and what is said around them, for a grid with [columns]. Every card is an item of its own: a few hundred can be open.
 *
 * @param actions `null` while images are being selected: opening a section would end that.
 */
internal fun SectionGrid.toParts(columns: Int, contactTimes: Int, actions: SectionActions?): List<GridPart> = buildList {
    val inRows = columns * ROWS
    add(GridPart("sections") { SectionsHeading(this@toParts, hasMore = cards.size > inRows, actions) })
    if (hasFailed) add(GridPart("sections-failed") { FailedSections(actions?.onRetry) })
    (if (isOpen) cards else cards.take(inRows)).forEach { card ->
        add(GridPart("section:${card.id}", "section", isWide = false) { Card(card, contactTimes, canChange, actions) })
    }
    add(GridPart("outside") { OutsideHeading(imagesOutside) })
    if (outside != OutsideSections.Images) add(GridPart("outside-none") { NoImages(outside, actions?.onRetry) })
}

@Composable
private fun SectionsHeading(sections: SectionGrid, hasMore: Boolean, actions: SectionActions?) = Row(
    modifier = Modifier.fillMaxWidth(),
    verticalAlignment = Alignment.CenterVertically,
) {
    Heading(stringResource(Res.string.collections_sections), Modifier.weight(1f))
    if (hasMore) {
        LinkText(
            if (sections.isOpen) {
                stringResource(Res.string.collections_sections_fewer)
            } else {
                stringResource(Res.string.collections_sections_all, sections.cards.size)
            },
            actions?.onToggled,
        )
    }
}

@Composable
private fun OutsideHeading(imagesOutside: Int?) = Heading(
    if (imagesOutside == null || imagesOutside == 0) {
        stringResource(Res.string.collections_outside)
    } else {
        pluralStringResource(Res.plurals.collections_outside_count, imagesOutside, imagesOutside)
    },
    Modifier.padding(top = MagnestTheme.dimens.spaceSmall),
)

/** Written in capitals, read out as words. */
@Composable
private fun Heading(text: String, modifier: Modifier = Modifier) = Text(
    text = text.uppercase(),
    style = MagnestTheme.typography.labelMedium,
    color = MagnestTheme.colors.textSecondary,
    modifier = modifier.semantics {
        heading()
        contentDescription = text
    },
)

@Composable
private fun LinkText(text: String, onClick: (() -> Unit)?) = Box(
    modifier = Modifier
        .clip(RoundedCornerShape(MagnestTheme.dimens.radiusSmall))
        .clickable(enabled = onClick != null, role = Role.Button, onClick = { onClick?.invoke() })
        .heightIn(min = MagnestTheme.dimens.touchTarget)
        .padding(horizontal = MagnestTheme.dimens.spaceTiny),
    contentAlignment = Alignment.Center,
) {
    Text(text = text, style = MagnestTheme.typography.labelLarge, color = MagnestTheme.colors.primary)
}

/** "Rename section" and "Delete section": on a card and on the page of the section. */
@Composable
internal fun sectionMenuItems(canChange: Boolean, onRename: () -> Unit, onDelete: () -> Unit): Pair<MagnestMenuItem, MagnestMenuItem> =
    MagnestMenuItem(
        stringResource(Res.string.collections_section_rename),
        MagnestIcons.Edit,
        isEnabled = canChange,
        onClick = onRename,
    ) to MagnestMenuItem(
        stringResource(Res.string.collections_section_delete),
        MagnestIcons.Trash,
        isDestructive = true,
        isEnabled = canChange,
        onClick = onDelete,
    )

/** A long press opens its menu. */
@Composable
private fun Card(card: SectionCard, contactTimes: Int, canChange: Boolean, actions: SectionActions?) = Box {
    var isMenuOpen by remember { mutableStateOf(false) }
    CardFace(
        card,
        contactTimes,
        Modifier.combinedClickable(
            enabled = actions != null,
            role = Role.Button,
            onLongClickLabel = stringResource(Res.string.collections_section_open_menu),
            onLongClick = { isMenuOpen = true },
            onClick = { actions?.onOpen(card.id) },
        ),
    )
    if (actions != null) {
        MagnestMenu(
            isMenuOpen,
            sectionMenuItems(canChange, { actions.onRename(card.id) }, { actions.onDelete(card.id) }).toList(),
            onDismiss = { isMenuOpen = false },
            note = if (canChange) null else stringResource(Res.string.collections_menu_offline),
        )
    }
}

/** Read out as one button: the name and the number. All cards have the same height, so they stand in rows. */
@Composable
private fun CardFace(card: SectionCard, contactTimes: Int, onPress: Modifier) {
    val dimens = MagnestTheme.dimens
    val colors = MagnestTheme.colors
    val shape = RoundedCornerShape(dimens.radiusImage)
    Column(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .border(dimens.borderWidth, colors.outline, shape)
            .then(onPress),
    ) {
        val empty = @Composable { Box(Modifier.fillMaxSize().background(colors.surfaceVariant)) }
        MagnestRemoteImage(
            url = card.previewUrl,
            contentDescription = null,
            modifier = Modifier.fillMaxWidth().aspectRatio(CARD_IMAGE_RATIO),
            retryKey = contactTimes,
            placeholder = empty,
        )
        Column(Modifier.padding(horizontal = dimens.spaceMedium, vertical = dimens.spaceSmall)) {
            Text(
                text = card.name,
                style = MagnestTheme.typography.titleSmall,
                color = colors.onBackground,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = pluralStringResource(Res.plurals.collections_image_count, card.imageCount, card.imageCount),
                style = MagnestTheme.typography.bodySmall,
                color = colors.textSecondary,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun FailedSections(onRetry: (() -> Unit)?) = Row(
    horizontalArrangement = Arrangement.spacedBy(MagnestTheme.dimens.spaceSmall),
    verticalAlignment = Alignment.CenterVertically,
) {
    Note(stringResource(Res.string.collections_sections_failed), Modifier.weight(1f), TextAlign.Start)
    LinkText(stringResource(Res.string.collections_retry), onRetry)
}

@Composable
private fun NoImages(outside: OutsideSections, onRetry: (() -> Unit)?) = Column(
    modifier = Modifier.fillMaxWidth().padding(vertical = MagnestTheme.dimens.spaceRegular),
    horizontalAlignment = Alignment.CenterHorizontally,
) {
    when (outside) {
        OutsideSections.Images -> Unit
        OutsideSections.Loading -> MagnestLoader(color = MagnestTheme.colors.primary)
        OutsideSections.AllSorted -> Note(stringResource(Res.string.collections_outside_none))
        OutsideSections.Empty -> Note(stringResource(Res.string.collections_collection_empty_message))
        OutsideSections.NotAllowed -> Note(stringResource(Res.string.collections_not_allowed))
        OutsideSections.Failed -> {
            Note(stringResource(Res.string.collections_images_failure_message))
            LinkText(stringResource(Res.string.collections_retry), onRetry)
        }
    }
}

@Composable
private fun Note(text: String, modifier: Modifier = Modifier, align: TextAlign = TextAlign.Center) = Text(
    text = text,
    style = MagnestTheme.typography.bodyMedium,
    color = MagnestTheme.colors.textSecondary,
    textAlign = align,
    modifier = modifier,
)
