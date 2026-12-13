package com.barberia.citas

import android.app.Activity
import android.view.ViewGroup
import android.view.WindowInsets

/** Pone el marco dorado a toda la pantalla y evita que la barra del celular tape los botones de abajo. */
object Marco {
    fun aplicar(act: Activity) {
        val c = act.findViewById<ViewGroup>(android.R.id.content)
        c.foreground = act.getDrawable(R.drawable.marco)
        val d = act.resources.displayMetrics.density
        val base = (8 * d).toInt() // espacio para que nada toque el marco
        c.setPadding(base, base, base, base)
        c.setOnApplyWindowInsetsListener { v, ins ->
            // Si la barra de navegación queda encima de la app, se deja ese espacio abajo
            val nav = ins.getInsets(WindowInsets.Type.navigationBars()).bottom
            val loc = IntArray(2).also { v.getLocationOnScreen(it) }
            val tapa = (loc[1] + v.height) - (v.rootView.height - nav)
            v.setPadding(base, base, base, base + if (nav > 0 && tapa > 0) tapa else 0)
            ins
        }
        c.post { c.requestApplyInsets() }
    }
}
