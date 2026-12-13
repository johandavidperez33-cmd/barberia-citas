package com.barberia.citas

import android.content.Context
import android.content.Intent
import android.text.SpannableString
import android.text.style.StrikethroughSpan
import android.widget.RemoteViews
import android.widget.RemoteViewsService
import java.time.LocalDate

/** Llena UNA columna del widget. El extra "estado" dice cuál: pendientes, hechas o canceladas. */
class CitasWidgetServicio : RemoteViewsService() {
    override fun onGetViewFactory(intent: Intent): RemoteViewsFactory =
        Fabrica(applicationContext, intent.getStringExtra("estado") ?: Cita.PENDIENTE)

    private class Fabrica(private val ctx: Context, private val estado: String) : RemoteViewsFactory {
        private var citas: List<Cita> = emptyList()

        override fun onDataSetChanged() {
            citas = Db(ctx).delDia(LocalDate.now().toString()).filter { it.estado == estado }
        }

        override fun getViewAt(pos: Int): RemoteViews {
            val v = RemoteViews(ctx.packageName, R.layout.widget_fila)
            val c = citas.getOrNull(pos) ?: return v
            val color = when (estado) {
                Cita.LLEGO -> 0xFF6FCF97.toInt(); Cita.CANCELADA -> 0xFFEB5757.toInt(); else -> 0xFFF3D98B.toInt()
            }
            v.setTextViewText(R.id.wfHora, c.hora12.replace(" a. m.", "a").replace(" p. m.", "p"))
            v.setTextColor(R.id.wfHora, color)
            // ✓ hecha en verde · ✕ cancelada en rojo y tachada · pendiente en blanco
            val nombre: CharSequence = when (estado) {
                Cita.LLEGO -> "✓ ${c.cliente}"
                Cita.CANCELADA -> SpannableString("✕ ${c.cliente}").apply { setSpan(StrikethroughSpan(), 2, length, 0) }
                else -> c.cliente
            }
            v.setTextViewText(R.id.wfCliente, nombre)
            v.setTextColor(R.id.wfCliente, if (estado == Cita.PENDIENTE) 0xFFF4EFE4.toInt() else color)
            v.setOnClickFillInIntent(R.id.wfFila, Intent()) // tocar una cita abre la app
            return v
        }

        override fun getCount() = citas.size
        override fun getViewTypeCount() = 1
        override fun getItemId(pos: Int) = pos.toLong()
        override fun hasStableIds() = false
        override fun getLoadingView(): RemoteViews? = null
        override fun onCreate() {}
        override fun onDestroy() {}
    }
}
