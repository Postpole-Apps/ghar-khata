package com.postpole.gharkhata.widget

import android.appwidget.AppWidgetManager
import android.content.Context
import android.content.Intent
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import com.postpole.gharkhata.analytics.guarded
import com.postpole.gharkhata.analytics.reportNonFatal
import com.postpole.gharkhata.data.ProviderRepository
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

@EntryPoint
@InstallIn(SingletonComponent::class)
interface TodayWidgetEntryPoint {
    fun providerRepository(): ProviderRepository
}

internal fun Context.widgetRepository(): ProviderRepository =
    EntryPointAccessors.fromApplication(applicationContext, TodayWidgetEntryPoint::class.java).providerRepository()

/** Receiver for the Today widget; also rolls the shown day over on date / time-zone / clock changes. */
class TodayWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = TodayWidget()

    override fun onEnabled(context: Context) {
        super.onEnabled(context)
        MidnightScheduler.schedule(context)
    }

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        super.onUpdate(context, appWidgetManager, appWidgetIds)
        // Alarms are wiped on reboot; the system sends APPWIDGET_UPDATE after boot and app updates, so re-arm midnight here.
        MidnightScheduler.schedule(context)
    }

    override fun onDisabled(context: Context) {
        super.onDisabled(context)
        MidnightScheduler.cancel(context)
    }

    override fun onReceive(context: Context, intent: Intent) {
        // A failure in Glance's own handling must not crash the app process.
        guarded(Unit, { reportNonFatal("TodayWidgetReceiver", TodayWidgetUpdater.analyticsOrNull(context), it) }) {
            super.onReceive(context, intent)
        }
        when (intent.action) {
            MidnightScheduler.ACTION_MIDNIGHT, Intent.ACTION_DATE_CHANGED, Intent.ACTION_TIMEZONE_CHANGED, Intent.ACTION_TIME_CHANGED -> {
                val pending = goAsync()
                CoroutineScope(SupervisorJob() + Dispatchers.Default).launch {
                    try {
                        TodayWidgetUpdater.refresh(context)
                    } finally {
                        pending.finish()
                    }
                }
            }
        }
    }
}
