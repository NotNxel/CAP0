package com.cap0.studio

import android.app.Application
import android.content.Context
import com.cap0.studio.ai.GeminiStylist
import com.cap0.studio.data.ImageStore
import com.cap0.studio.data.SettingsStore
import com.cap0.studio.data.WardrobeRepository
import com.cap0.studio.data.db.Cap0Database
import com.cap0.studio.scraper.ProductScraper
import com.cap0.studio.vision.Segmenter
import com.cap0.studio.weather.WeatherService
import java.util.concurrent.TimeUnit
import okhttp3.OkHttpClient

/** Manual DI graph — small enough that a framework would only add weight. */
class AppContainer(context: Context) {
    val app: Context = context.applicationContext
    val db: Cap0Database = Cap0Database.build(app)
    val settings = SettingsStore(app)
    val images = ImageStore(app)
    val repo = WardrobeRepository(db, images, settings)
    val http: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .build()
    val scraper = ProductScraper(http)
    val segmenter = Segmenter(app)
    val weather = WeatherService(http, app)
    val gemini = GeminiStylist(http)
}

class Cap0Application : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        container.segmenter.prefetchModel()
    }
}
