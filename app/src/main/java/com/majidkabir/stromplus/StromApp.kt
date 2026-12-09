package com.majidkabir.stromplus

import android.app.Application
import com.majidkabir.stromplus.data.Store
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class StromApp : Application() {
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    lateinit var store: Store
        private set

    override fun onCreate() {
        super.onCreate()
        store = Store(this, scope)
        com.majidkabir.stromplus.data.Reminders.load(this)
        scope.launch {
            // Keep widgets fresh only when there are some.
            val ids = runCatching { androidx.glance.appwidget.GlanceAppWidgetManager(this@StromApp).getGlanceIds(com.majidkabir.stromplus.widget.PriceWidget::class.java) }.getOrDefault(emptyList())
            if (ids.isNotEmpty()) com.majidkabir.stromplus.widget.WidgetWorker.schedule(this@StromApp)
        }
    }
}
