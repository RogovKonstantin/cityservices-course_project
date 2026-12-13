package ru.course.cityservices.core

import android.content.Context
import android.util.Log
import androidx.room.Room
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import ru.course.cityservices.analytic.AnalyticsTracker
import ru.course.cityservices.data.CatalogDataRepository
import ru.course.cityservices.data.RequestsDataRepository
import ru.course.cityservices.data.SessionDataRepository
import ru.course.cityservices.domain.RefreshRequestsUseCase
import ru.course.cityservices.domain.SubmitRequestUseCase
import ru.course.cityservices.network.FakeApi
import ru.course.cityservices.network.FileDemoRequestJournal
import ru.course.cityservices.storage.AppDatabase
import ru.course.cityservices.storage.SessionStore
import ru.course.cityservices.storage.migrateRequestsToV2

class AppContainer(context: Context) {
    private val api = FakeApi(FileDemoRequestJournal(context.filesDir.resolve("demo-server-requests.json")))
    private val database = Room.databaseBuilder(context, AppDatabase::class.java, "city-services.db")
        .addMigrations(migrateRequestsToV2)
        .build()

    val analytics = AnalyticsTracker { event, params -> Log.d("CityAnalytics", "$event $params") }
    val catalog = CatalogDataRepository(api)
    val requests = RequestsDataRepository(api, database.requestDao())
    val sessions = SessionCoordinator(
        appScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate),
        sessions = SessionDataRepository(api, SessionStore(context)),
        submitRequest = SubmitRequestUseCase(requests),
        refreshRequests = RefreshRequestsUseCase(requests),
        notificationStore = NotificationStore(),
        analytics = analytics,
    )
}
