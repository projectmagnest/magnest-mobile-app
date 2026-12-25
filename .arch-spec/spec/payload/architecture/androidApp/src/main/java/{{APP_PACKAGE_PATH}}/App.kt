package {{APP_PACKAGE}}

import android.app.Application
import {{ROOT_PACKAGE}}.shared.SharedApp

/**
 * The Android process. Everything the app is lives in `:shared`; this class only creates it, once, and says whether this
 * is a debug build. Nothing else is registered or started here: see `startShared` in `:shared`.
 */
class App : Application() {

    lateinit var shared: SharedApp
        private set

    override fun onCreate() {
        super.onCreate()
        shared = SharedApp(context = this, isDebug = BuildConfig.DEBUG)
    }
}
