package ru.course.cityservices

import android.app.Application
import ru.course.cityservices.core.AppContainer

class CityServicesApplication : Application() {
    val container by lazy { AppContainer(this) }
}
