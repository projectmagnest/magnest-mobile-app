package {{ROOT_PACKAGE}}.shared.session

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.compose.composable
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesIntoMap
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.binding
import dev.zacsweers.metrox.viewmodel.ViewModelKey
import dev.zacsweers.metrox.viewmodel.metroViewModel
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource
import {{ROOT_PACKAGE}}.auth.AuthManager
import {{ROOT_PACKAGE}}.featureapi.FeatureApi
import {{ROOT_PACKAGE}}.libui.ui.compose.uikit.{{THEME_PREFIX}}Button
import {{ROOT_PACKAGE}}.libui.ui.compose.uikit.{{THEME_PREFIX}}TextField
import {{ROOT_PACKAGE}}.libui.ui.theme.{{THEME_PREFIX}}Theme
import {{ROOT_PACKAGE}}.network.server.ServerProvider
import {{ROOT_PACKAGE}}.shared.resources.Res
import {{ROOT_PACKAGE}}.shared.resources.session_placeholder_action
import {{ROOT_PACKAGE}}.shared.resources.session_placeholder_token

/**
 * PLACEHOLDER — delete this file when the app has its sign-in feature. It takes a token as text, so the session can be tried before
 * the real sign-in exists. The real one is an ordinary feature trio whose interactor ends in `authManager.signIn(server, token)`.
 */
internal class PlaceholderSignInFeature : FeatureApi {

    override fun registerGraph(navGraphBuilder: NavGraphBuilder, navController: NavHostController) {
        navGraphBuilder.composable(route = ROUTE) {
            val viewModel = metroViewModel<PlaceholderSignInViewModel>()
            PlaceholderSignInScreen(onSignIn = viewModel::signIn)
        }
    }

    companion object {
        const val ROUTE = "session/sign-in"
    }
}

@Inject
@ViewModelKey
@ContributesIntoMap(AppScope::class, binding = binding<ViewModel>())
internal class PlaceholderSignInViewModel(
    private val authManager: AuthManager,
    private val servers: ServerProvider,
) : ViewModel() {

    /** The host leaves this screen when the session becomes live. */
    fun signIn(token: String) {
        val server = servers.current.value ?: return
        if (token.isBlank()) return
        viewModelScope.launch { authManager.signIn(server, token.trim()) }
    }
}

@Composable
private fun PlaceholderSignInScreen(onSignIn: (String) -> Unit) {
    // Not `rememberSaveable`: a credential does not belong in saved state.
    var token by remember { mutableStateOf("") }
    val dimens = {{THEME_PREFIX}}Theme.dimens
    Column(
        modifier = Modifier.fillMaxSize().safeDrawingPadding().padding(dimens.spaceMedium),
        verticalArrangement = Arrangement.spacedBy(dimens.spaceMedium, Alignment.CenterVertically),
    ) {
        {{THEME_PREFIX}}TextField(
            value = token,
            onValueChange = { token = it },
            label = stringResource(Res.string.session_placeholder_token),
            visualTransformation = PasswordVisualTransformation(),
        )
        {{THEME_PREFIX}}Button(
            text = stringResource(Res.string.session_placeholder_action),
            onClick = { onSignIn(token) },
            enabled = token.isNotBlank(),
            modifier = Modifier.fillMaxWidth(),
        )
    }
}
