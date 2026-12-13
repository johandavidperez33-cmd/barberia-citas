package com.barberia.citas

import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import android.widget.RemoteViewsService
import java.time.LocalDate

/** Llena la lista del widget: secciones "Hoy", "Completadas" y "Canceladas" con las citas del día. */
class CitasWidgetServicio : RemoteViewsService() {
    override fun onGetViewFactory(intent: Intent): RemoteViewsFactory = Fabrica(applicationContext)

    private class Fabrica(private val ctx: Context) : RemoteViewsFactory {
        /** Cada fila es un título de sección (String) o una cita. */
        private var filas: List<Any> = emptyList()

        override fun onDataSetChanged() {
            val hoy = Db(ctx).delDia(LocalDate.now().toString())
            val r = mutableListOf<Any>()
            fun seccion(titulo: String, lista: List<Cita>) {
                if (lista.isEmpty()) return
                r.add("$titulo · ${lista.size}"); r.addAll(lista)
            }
            seccion("✂ CITAS DE HOY", hoy.filter { it.estado == Cita.PENDIENTE })
            seccion("✓ COMPLETADAS", hoy.filter { it.estado == Cita.LLEGO })
            seccion("✕ CANCELADAS", hoy.filter { it.estado == Cita.CANCELADA })
            filas = r
        }

        override fun getViewAt(pos: Int): RemoteViews {
            val f = filas.getOrNull(pos) ?: return RemoteViews(ctx.packageName, R.layout.widget_seccion)
            if (f is String) return RemoteViews(ctx.packageName, R.layout.widget_seccion).apply {
                setTextViewText(R.id.wsTitulo, f)
            }
            val c = f as Cita
            return RemoteViews(ctx.packageName, R.layout.widget_fila).apply {
                setTextViewText(R.id.wfHora, c.hora12.replace(" a. m.", "a").replace(" p. m.", "p"))
                // ✓ hecha / ✕ cancelada: se distingue con símbolo, color y la palabra al lado
                setTextViewText(R.id.wfCliente, when (c.estado) {
                    Cita.LLEGO -> "✓ ${c.cliente}"; Cita.CANCELADA -> android.text.SpannableString("✕ ${c.cliente}").apply { setSpan(android.text.style.StrikethroughSpan(), 2, length, 0) }; else -> c.cliente
                })
                setTextViewText(R.id.wfServicio, when (c.estado) {
                    Cita.LLEGO -> "Hecha"; Cita.CANCELADA -> "Cancelada"; else -> c.servicio
                })
                setTextColor(R.id.wfServicio, when (c.estado) {
                    Cita.LLEGO -> 0xFF6FCF97.toInt(); Cita.CANCELADA -> 0xFFEB5757.toInt(); else -> 0xFF9A9A9A.toInt()
                })
                setTextColor(R.id.wfCliente, when (c.estado) {
                    Cita.LLEGO -> 0xFF6FCF97.toInt(); Cita.CANCELADA -> 0xFFEB5757.toInt(); else -> 0xFFFFFFFF.toInt()
                })
                setTextColor(R.id.wfHora, when (c.estado) {
                    Cita.LLEGO -> 0xFF6FCF97.toInt(); Cita.CANCELADA -> 0xFFEB5757.toInt(); else -> 0xFFFFFFFF.toInt()
                })
                setOnClickFillInIntent(R.id.wfFila, Intent()) // tocar una cita abre la app
            }
        }

        override fun getCount() = filas.size
        override fun getViewTypeCount() = 2
        override fun getItemId(pos: Int) = pos.toLong()
        override fun hasStableIds() = false
        override fun getLoadingView(): RemoteViews? = null
        override fun onCreate() {}
        override fun onDestroy() {}
    }
}
