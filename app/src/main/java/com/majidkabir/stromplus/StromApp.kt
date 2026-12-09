package com.majidkabir.stromplus

import android.app.Application
import com.majidkabir.stromplus.data.Store
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

class StromApp : Application() {
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    lateinit var store: Store
        private set

    override fun onCreate() {
        super.onCreate()
        store = Store(this, scope)
        com.majidkabir.stromplus.data.Reminders.load(this)
    }
}
