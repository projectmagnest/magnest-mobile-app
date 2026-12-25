package io.projectmagnest.saving.ui.sheet

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.CreationExtras
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.Assisted
import dev.zacsweers.metro.AssistedFactory
import dev.zacsweers.metro.AssistedInject
import dev.zacsweers.metro.ContributesIntoMap
import dev.zacsweers.metrox.viewmodel.ViewModelAssistedFactory
import dev.zacsweers.metrox.viewmodel.ViewModelAssistedFactoryKey
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import io.projectmagnest.libui.base.BaseViewModel
import io.projectmagnest.libui.base.state.ViewModelState
import io.projectmagnest.libui.base.state.upd
import io.projectmagnest.saving.domain.SavingInteractor
import io.projectmagnest.saving.domain.draft.DraftResult

/**
 * The sheet for shared images. It copies them the moment it opens, one after another, because the access can end with the window. Without a
 * server it copies nothing. However it is left, its copies are deleted: a tap, or Android closing the window. Only a killed process
 * keeps them, and the sheet that Android then brings back finds them through the saved state.
 */
@AssistedInject
class SaveSheetViewModel(
    @Assisted private val savedState: SavedStateHandle,
    private val interactor: SavingInteractor,
) : BaseViewModel(),
    SaveSheetViewModelContract {

    @AssistedFactory
    @ViewModelAssistedFactoryKey(SaveSheetViewModel::class)
    @ContributesIntoMap(AppScope::class)
    fun interface Factory : ViewModelAssistedFactory {
        override fun create(extras: CreationExtras): SaveSheetViewModel = create(extras.createSavedStateHandle())
        fun create(savedState: SavedStateHandle): SaveSheetViewModel
    }

    private data class State(val isConnected: Boolean? = null, val images: List<DraftResult?> = emptyList()) : ViewModelState {
        fun toUxState(): SaveSheetUxState = when (isConnected) {
            null -> SaveSheetUxState.Loading
            false -> SaveSheetUxState.NotConnected
            true -> SaveSheetUxState.Images(images.map { it.toSheetImage() })
        }
    }

    private val draft: String = savedState[DRAFT] ?: interactor.newDraft().also { savedState[DRAFT] = it }
    private var addresses: List<String>? = null

    private val mState = MutableStateFlow(State())

    override val uiState: StateFlow<SaveSheetUxState> = mState
        .map { it.toUxState() }
        .stateIn(viewModelScope, SharingStarted.Eagerly, mState.value.toUxState())

    override var uiCallbacks: SaveSheetViewModelContract.UiCallbacks? = null

    override fun onImagesShared(addresses: List<String>) {
        if (this.addresses != null) return
        this.addresses = addresses
        mState.upd { copy(images = List(addresses.size) { null }) }
        viewModelScope.launch {
            val isConnected = interactor.isConnected()
            mState.upd { copy(isConnected = isConnected) }
            if (isConnected) copyAll(addresses)
        }
    }

    override fun onCancel() {
        uiCallbacks?.close()
    }

    override fun onConnect() {
        uiCallbacks?.connect()
    }

    override fun onCleared() {
        interactor.discard(draft)
        super.onCleared()
    }

    private suspend fun copyAll(addresses: List<String>) = addresses.forEachIndexed { index, address ->
        val result = interactor.copy(draft, index, address)
        mState.upd { copy(images = images.toMutableList().also { it[index] = result }) }
    }

    private companion object {
        const val DRAFT = "draft"
    }
}

private fun DraftResult?.toSheetImage(): SheetImage = when (this) {
    null -> SheetImage.Preparing
    is DraftResult.Refused -> SheetImage.Refused(reason)
    is DraftResult.Ready -> with(draft.image) { SheetImage.Ready(draft.file.toString(), width, height, fileSize(sizeBytes)) }
}
