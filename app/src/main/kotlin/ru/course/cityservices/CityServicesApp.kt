package ru.course.cityservices

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import ru.course.cityservices.core.AppContainer
import ru.course.cityservices.core.SessionState
import ru.course.cityservices.domain.Submission
import ru.course.cityservices.ui.screen.LoginScreen
import ru.course.cityservices.ui.screen.LoginViewModel
import ru.course.cityservices.ui.screen.NotificationsScreen
import ru.course.cityservices.ui.screen.RequestsScreen
import ru.course.cityservices.ui.screen.RequestsViewModel
import ru.course.cityservices.ui.screen.ServiceDetailScreen
import ru.course.cityservices.ui.screen.ServiceDetailViewModel
import ru.course.cityservices.ui.screen.ServicesScreen
import ru.course.cityservices.ui.screen.ServicesViewModel
import ru.course.cityservices.ui.screen.SessionScreenModels
import ru.course.cityservices.ui.screen.message

private enum class Screen { CATALOG, SERVICE, REQUESTS, NOTIFICATIONS }

@Composable
fun CityServicesApp(container: AppContainer) {
    val session by container.sessions.session.collectAsStateWithLifecycle()
    val models: SessionScreenModels = viewModel(factory = viewModelFactory {
        initializer { SessionScreenModels(container.sessions) }
    })

    Scaffold { padding ->
        Box(Modifier.padding(padding)) {
            when (val state = session) {
                SessionState.Starting, SessionState.SigningOut -> LoadingScreen()
                is SessionState.SignedOut -> {
                    val login: LoginViewModel = viewModel(factory = viewModelFactory {
                        initializer { LoginViewModel(container.sessions) }
                    })
                    val ui by login.state.collectAsStateWithLifecycle()
                    LoginScreen(ui, state.restoreError?.message(), login::login)
                }
                is SessionState.SignedIn -> key(state.id) {
                    SignedInScreens(container, state, models.forSession(state.id))
                }
            }
        }
    }
}

@Composable
private fun SignedInScreens(container: AppContainer, session: SessionState.SignedIn, owner: ViewModelStoreOwner) {
    var screen by rememberSaveable { mutableStateOf(Screen.CATALOG) }
    var selectedId by rememberSaveable { mutableStateOf<Long?>(null) }
    val catalog: ServicesViewModel = viewModel(owner, factory = viewModelFactory {
        initializer { ServicesViewModel(container.catalog, container.analytics, container.sessions) }
    })
    val detail: ServiceDetailViewModel = viewModel(owner, factory = viewModelFactory {
        initializer { ServiceDetailViewModel(container.sessions, session.id) }
    })
    val catalogState by catalog.state.collectAsStateWithLifecycle()
    val back = { screen = Screen.CATALOG }
    val submission by detail.state.collectAsStateWithLifecycle()

    when (screen) {
        Screen.CATALOG -> ServicesScreen(
            state = catalogState,
            username = session.user.username,
            logoutError = session.logoutError?.message(),
            onRetry = catalog::load,
            onOpen = { service ->
                catalog.serviceOpened(service.id)
                detail.open()
                selectedId = service.id
                screen = Screen.SERVICE
            },
            onRequests = {
                detail.open()
                screen = Screen.REQUESTS
            },
            onNotifications = { screen = Screen.NOTIFICATIONS },
            onLogout = { container.sessions.logout(session.id) },
        )
        Screen.SERVICE -> {
            val service = catalogState.services.firstOrNull { it.id == selectedId }
            BackHandler { if (!submission.sending) back() }
            when {
                service != null -> {
                    LaunchedEffect(submission.result) {
                        if (submission.result != null) screen = Screen.REQUESTS
                    }
                    ServiceDetailScreen(service, submission, back) { comment, address ->
                        detail.submit(service.id, comment, address)
                    }
                }
                catalogState.loading -> LoadingScreen()
                else -> LaunchedEffect(Unit) { back() }
            }
        }
        Screen.REQUESTS -> {
            BackHandler(onBack = back)
            val history: RequestsViewModel = viewModel(owner, factory = viewModelFactory {
                initializer { RequestsViewModel(container.requests, container.sessions, session) }
            })
            val state by history.state.collectAsStateWithLifecycle()
            val queued = submission.result as? Submission.Queued
            RequestsScreen(state, queued?.reason?.message(), history::select, history::refresh, back)
        }
        Screen.NOTIFICATIONS -> {
            BackHandler(onBack = back)
            val notifications by container.sessions.notifications.collectAsStateWithLifecycle()
            NotificationsScreen(notifications, { container.sessions.markRead(session.id, it) }, back)
        }
    }
}

@Composable
private fun LoadingScreen() {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        CircularProgressIndicator()
    }
}
