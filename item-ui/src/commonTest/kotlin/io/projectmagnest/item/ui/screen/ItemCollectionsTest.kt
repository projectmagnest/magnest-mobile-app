package io.projectmagnest.item.ui.screen

import io.projectmagnest.content.PlaceInCollection
import androidx.lifecycle.SavedStateHandle
import io.projectmagnest.content.CollectionEntry
import io.projectmagnest.content.EditFailure
import io.projectmagnest.content.ListFailure
import io.projectmagnest.content.NameProblem
import io.projectmagnest.content.NamedCollection
import io.projectmagnest.content.RemoveImagesResult
import io.projectmagnest.content.SaveCollectionResult
import io.projectmagnest.content.ServerContact
import io.projectmagnest.coretesting.runMainTest
import io.projectmagnest.editing.NewCollectionField
import io.projectmagnest.editing.NewCollectionProblem
import io.projectmagnest.item.ui.api.ItemRoutes
import kotlinx.coroutines.CompletableDeferred
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Instant

/** MOB-LIB-9 with CORE-COL-2, 3 and 6: the collections of an image. */
class ItemCollectionsTest {

    private val interactor = FakeItemInteractor()
    private val savedState = SavedStateHandle(mapOf(ItemRoutes.ARG_ID to "i1", ItemRoutes.ARG_IN to ItemRoutes.IN_LIBRARY))
    private val then = PlaceInCollection(Instant.fromEpochSeconds(77), "p")

    private fun vm() = ItemViewModel(savedState, interactor).also { it.onDetailsOpened() }

    private val ItemViewModel.ux get() = uiState.value
    private val ItemViewModel.collections get() = assertNotNull(ux.collections)
    private val ItemViewModel.chips get() = collections.chips
    private val ItemViewModel.picker get() = assertNotNull(ux.chooser?.picker)
    private val ItemViewModel.ticked get() = picker.rows.filter { it.isSelected }.map { it.id }

    private fun created(id: String, name: String) =
        SaveCollectionResult.Saved(CollectionEntry.Collection(id, name, null, 0, emptyList()))

    @Test
    fun `a tick changes at once and is marked until the server has it`() = runMainTest {
        val vm = vm()
        vm.onChooserOpened()
        assertEquals(listOf<String?>("c"), vm.ticked)

        vm.onCollectionPicked("s")
        assertEquals(listOf<String?>("c", "s"), vm.ticked)
        assertTrue(vm.picker.rows.last().isBusy)
        vm.onCollectionPicked("s")
        assertEquals(1, interactor.additions.size, "a second tap waits")

        interactor.additions.single().third.complete(null)
        assertEquals(listOf<String?>("c", "s"), vm.ticked)
        assertFalse(vm.picker.rows.last().isBusy)
        assertEquals(listOf(CollectionChip("c", "Mountains"), CollectionChip("s", "Night skies")), vm.chips)
    }

    @Test
    fun `the list opens when there is something in it`() = runMainTest {
        val gate = CompletableDeferred<Unit>()
        interactor.namesGate = gate
        val vm = vm()
        vm.onChooserOpened()
        assertNull(vm.ux.chooser)
        assertTrue(vm.collections.isOpening)

        gate.complete(Unit)
        assertEquals(listOf<String?>("c"), vm.ticked)
        assertFalse(vm.collections.isOpening)
    }

    @Test
    fun `a tick that failed jumps back and says why`() = runMainTest {
        val vm = vm()
        vm.onChooserOpened()
        vm.onCollectionPicked("s")
        interactor.additions.single().third.complete(EditFailure(ListFailure.Unavailable))

        assertEquals(listOf<String?>("c"), vm.ticked)
        assertEquals(CollectionProblem.Failed, vm.ux.chooser?.problem)
        vm.onCollectionPicked("s")
        assertNull(vm.ux.chooser?.problem)
    }

    @Test
    fun `taken out in the details it can be put back in its old place`() = runMainTest {
        val vm = vm()
        vm.onRemovedFrom("c")
        assertEquals(listOf(CollectionChip("c", "Mountains", isBusy = true)), vm.chips)
        interactor.removals.single().second.complete(RemoveImagesResult.Removed(mapOf("i1" to then)))
        assertEquals(emptyList(), vm.chips)
        assertEquals("Mountains", vm.collections.removedFrom?.name)

        vm.onRemovalUndone()
        assertNull(vm.collections.removedFrom)
        assertEquals(mapOf<String, PlaceInCollection?>("i1" to then), interactor.additions.single().second)
        interactor.additions.single().third.complete(null)
        assertEquals(listOf(CollectionChip("c", "Mountains")), vm.chips)
    }

    @Test
    fun `the offer to undo ends with its own time only`() = runMainTest {
        val vm = vm()
        vm.onRemovedFrom("c")
        interactor.removals.single().second.complete(RemoveImagesResult.Removed(emptyMap()))
        val number = assertNotNull(vm.collections.removedFrom).number

        vm.onRemovalNoticeSeen(number - 1)
        assertNotNull(vm.collections.removedFrom)
        vm.onRemovalNoticeSeen(number)
        assertNull(vm.collections.removedFrom)
    }

    @Test
    fun `a new collection gets the image`() = runMainTest {
        val vm = vm()
        vm.onChooserOpened()
        vm.onNewCollection()
        vm.onNewCollectionNameChange("Dunes")
        vm.onNewCollectionNameDone()
        interactor.creations.single().second.complete(created("d", "Dunes"))

        assertNull(vm.picker.newCollection)
        assertEquals("d", interactor.additions.single().first)
        assertEquals(listOf<String?>("d", "c", "s"), vm.picker.rows.map { it.id })
        interactor.additions.single().third.complete(null)
        assertEquals(listOf<String?>("d", "c"), vm.ticked)
    }

    @Test
    fun `a bad name stays in the field`() = runMainTest {
        val vm = vm()
        vm.onChooserOpened()
        vm.onNewCollection()
        vm.onNewCollectionNameDone()
        assertEquals(NewCollectionProblem.Name(NameProblem.EMPTY), vm.picker.newCollection?.problem)
        vm.onNewCollectionNameChange("mountains")
        vm.onNewCollectionNameDone()
        interactor.creations.single().second.complete(SaveCollectionResult.BadName(NameProblem.TAKEN))

        assertEquals(NewCollectionField("mountains", NewCollectionProblem.Name(NameProblem.TAKEN)), vm.picker.newCollection)
        assertEquals(0, interactor.additions.size)
    }

    @Test
    fun `Done creates what is in the field and closes when that worked`() = runMainTest {
        val vm = vm()
        vm.onChooserOpened()
        vm.onNewCollection()
        vm.onNewCollectionNameChange("Dunes")
        vm.onChooserDone()
        assertNotNull(vm.ux.chooser)
        interactor.creations.single().second.complete(created("d", "Dunes"))

        assertNull(vm.ux.chooser)
        assertTrue(vm.ux.areDetailsOpen)
        assertEquals(CollectionChip("d", "Dunes", isBusy = true), vm.chips.last())
    }

    @Test
    fun `a typed name is asked about before it is given up and survives that Android closes the app`() = runMainTest {
        vm().apply {
            onChooserOpened()
            onNewCollection()
            onNewCollectionNameChange("Dunes")
        }
        val vm = vm()
        assertEquals("Dunes", vm.picker.newCollection?.name)

        vm.onChooserDismissed()
        assertEquals(true, vm.ux.chooser?.isLeaving)
        vm.onChooserKept()
        assertEquals("Dunes", vm.picker.newCollection?.name)
        vm.onChooserDismissed()
        vm.onChooserDiscarded()
        assertNull(vm.ux.chooser)
    }

    @Test
    fun `without a connection nothing can be changed`() = runMainTest {
        interactor.canEdit.value = false
        val vm = vm()
        assertFalse(vm.collections.isEnabled)
        vm.onChooserOpened()
        vm.onRemovedFrom("c")

        assertNull(vm.ux.chooser)
        assertEquals(CollectionProblem.NoConnection, vm.collections.problem)
        assertEquals(0, interactor.removals.size)
    }

    @Test
    fun `after a lost answer the server shows how it went`() = runMainTest {
        val vm = vm()
        vm.onRemovedFrom("c")
        interactor.contact.value = ServerContact(1, isLost = true)
        interactor.removals.single().second.complete(RemoveImagesResult.Failed(EditFailure(ListFailure.Unavailable, isKnown = false)))
        assertEquals(CollectionProblem.Unknown, vm.collections.problem)

        interactor.memberships = emptyMap()
        interactor.contact.value = ServerContact(2)
        assertEquals(emptyList(), vm.chips)
        assertNull(vm.collections.problem)
    }

    @Test
    fun `a collection deleted meanwhile leaves the list`() = runMainTest {
        val vm = vm()
        vm.onChooserOpened()
        interactor.names = listOf(NamedCollection("c", "Mountains"))
        vm.onCollectionPicked("s")
        interactor.additions.single().third.complete(EditFailure(ListFailure.Gone))

        assertEquals(CollectionProblem.Gone, vm.ux.chooser?.problem)
        assertEquals(listOf<String?>("c"), vm.picker.rows.map { it.id })
    }

    @Test
    fun `an answer for the image before does not reach the next one`() = runMainTest {
        val vm = vm()
        vm.onRemovedFrom("c")
        vm.onDetailsClosed()
        vm.onShown("i2")
        interactor.removals.single().second.complete(RemoveImagesResult.Failed(EditFailure(ListFailure.Unavailable)))

        assertNull(vm.collections.problem)
        assertEquals(listOf(CollectionChip("c", "Mountains")), vm.chips)
    }

    @Test
    fun `above ten collections they can be searched`() = runMainTest {
        interactor.names = List(11) { NamedCollection("n$it", "Name $it") }
        val vm = vm()
        vm.onChooserOpened()
        vm.onCollectionSearch(" 1")
        assertEquals(listOf<String?>("n1", "n10"), vm.picker.rows.map { it.id })

        interactor.names = null
        savedState.remove<Boolean>("collections")
        val offline = vm()
        offline.onChooserOpened()
        assertEquals(true, offline.ux.chooser?.hasFailed)
    }
}
