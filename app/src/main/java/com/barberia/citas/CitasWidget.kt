package com.barberia.citas

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import java.time.LocalDate
import java.time.LocalTime

/** Widget de pantalla principal: citas de hoy + botón para agendar rápido. */
class CitasWidget : AppWidgetProvider() {

    override fun onUpdate(ctx: Context, am: AppWidgetManager, ids: IntArray) = pintar(ctx, am, ids)

    companion object {
        fun pintar(ctx: Context, am: AppWidgetManager, ids: IntArray) {
            val hoy = Db(ctx).delDia(LocalDate.now().toString())
            val activas = hoy.filter { it.estado != Cita.CANCELADA }
            val ahora = LocalTime.now().toString().take(5)
            val prox = hoy.firstOrNull { it.estado == Cita.PENDIENTE && it.hora >= ahora }

            val v = RemoteViews(ctx.packageName, R.layout.widget_citas)
            v.setTextViewText(R.id.wTotal, if (activas.size == 1) "1 cita" else "${activas.size} citas")
            v.setTextViewText(R.id.wProxima, prox?.let { "Próxima: ${it.hora} · ${it.cliente}" } ?: "Sin citas pendientes")

            val abrirApp = PendingIntent.getActivity(ctx, 0, Intent(ctx, MainActivity::class.java),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
            val agendar = PendingIntent.getActivity(ctx, 1,
                Intent(ctx, NuevaCitaActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
            v.setOnClickPendingIntent(R.id.wCuerpo, abrirApp)
            v.setOnClickPendingIntent(R.id.wAgendar, agendar)

            // Lista que crece con las citas (secciones: hoy, completadas, canceladas)
            v.setRemoteAdapter(R.id.wLista, Intent(ctx, CitasWidgetServicio::class.java))
            v.setEmptyView(R.id.wLista, R.id.wVacio)
            v.setPendingIntentTemplate(R.id.wLista, PendingIntent.getActivity(ctx, 2, Intent(ctx, MainActivity::class.java),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE))
            am.updateAppWidget(ids, v)
            am.notifyAppWidgetViewDataChanged(ids, R.id.wLista)
        }
    }
}
