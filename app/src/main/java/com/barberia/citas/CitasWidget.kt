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
        /** Columnas del widget: lista, texto vacío y estado de las citas que muestra. */
        private val COLUMNAS = listOf(
            Triple(R.id.wLista1, R.id.wVacio1, Cita.PENDIENTE),
            Triple(R.id.wLista2, R.id.wVacio2, Cita.LLEGO),
            Triple(R.id.wLista3, R.id.wVacio3, Cita.CANCELADA),
        )

        fun pintar(ctx: Context, am: AppWidgetManager, ids: IntArray) {
            val hoy = Db(ctx).delDia(LocalDate.now().toString())
            val activas = hoy.filter { it.estado != Cita.CANCELADA }
            val ahora = LocalTime.now().toString().take(5)
            val prox = hoy.firstOrNull { it.estado == Cita.PENDIENTE && it.hora >= ahora }

            val v = RemoteViews(ctx.packageName, R.layout.widget_citas)
            v.setTextViewText(R.id.wTotal, if (activas.size == 1) "1 cita" else "${activas.size} citas")
            v.setTextViewText(R.id.wProxima, prox?.let { "· ${it.hora12} ${it.cliente}" } ?: "")
            // ⏰ Aviso dorado: solo desde X minutos antes hasta la hora exacta de la cita
            val rec = Ajustes(ctx).recordatorio
            val ya = LocalTime.now()
            val toca = if (rec <= 0) null else hoy.firstOrNull {
                val h = LocalTime.parse(it.hora)
                it.estado == Cita.PENDIENTE && ya.isBefore(h) && !ya.isBefore(h.minusMinutes(rec))
            }
            if (toca != null) {
                val faltan = java.time.Duration.between(ya, LocalTime.parse(toca.hora)).toMinutes() + 1
                v.setTextViewText(R.id.wAviso, "⏰ En $faltan min: ${toca.cliente} · ${toca.hora12} · ${toca.servicio}")
                v.setViewVisibility(R.id.wAviso, android.view.View.VISIBLE)
            } else v.setViewVisibility(R.id.wAviso, android.view.View.GONE)

            val abrirApp = PendingIntent.getActivity(ctx, 0, Intent(ctx, MainActivity::class.java),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
            val agendar = PendingIntent.getActivity(ctx, 1,
                Intent(ctx, NuevaCitaActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
            v.setOnClickPendingIntent(R.id.wCuerpo, abrirApp)
            v.setOnClickPendingIntent(R.id.wAgendar, agendar)

            // 3 columnas: cada una con su propia lista que se desliza
            val plantilla = PendingIntent.getActivity(ctx, 2, Intent(ctx, MainActivity::class.java),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE)
            for ((lista, vacio, estado) in COLUMNAS) {
                val i = Intent(ctx, CitasWidgetServicio::class.java).putExtra("estado", estado)
                i.data = android.net.Uri.parse("citas://columna/$estado") // distinto por columna
                v.setRemoteAdapter(lista, i)
                v.setEmptyView(lista, vacio)
                v.setPendingIntentTemplate(lista, plantilla)
            }
            am.updateAppWidget(ids, v)
            for (col in COLUMNAS) am.notifyAppWidgetViewDataChanged(ids, col.first)
        }
    }
}
