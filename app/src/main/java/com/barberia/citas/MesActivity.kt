package com.barberia.citas

import android.app.Activity
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.view.Gravity
import android.widget.Button
import android.widget.EditText
import android.widget.GridLayout
import android.widget.LinearLayout
import android.widget.TextView
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.TextStyle
import java.util.Locale

/** Calendario del mes: escribes el número del mes y ves cuántas citas hay cada día. Tocas un día y vas a él. */
class MesActivity : Activity() {

    private var mes: YearMonth = YearMonth.now()
    private lateinit var titulo: TextView
    private lateinit var grilla: GridLayout

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        intent.getStringExtra("fecha")?.let { mes = YearMonth.from(LocalDate.parse(it)) }
        val raiz = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(24, 24, 24, 24) }

        val fila = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL }
        val numero = EditText(this).apply {
            hint = "Mes (1-12)"; inputType = android.text.InputType.TYPE_CLASS_NUMBER
            layoutParams = LinearLayout.LayoutParams(0, -2, 1f)
        }
        val ir = Button(this).apply { text = "Ver" }
        ir.setOnClickListener {
            val n = numero.text.toString().toIntOrNull()
            if (n != null && n in 1..12) {
                // si el mes ya pasó este año, muestra el del año que viene
                val hoy = YearMonth.now()
                mes = YearMonth.of(hoy.year, n).let { if (it.isBefore(hoy)) it.plusYears(1) else it }
                pintar()
            } else numero.error = "Escribe un número del 1 al 12"
        }
        val ant = Button(this, null, 0, R.style.BotonBorde).apply { text = "◀"; setOnClickListener { mes = mes.minusMonths(1); pintar() } }
        val sig = Button(this, null, 0, R.style.BotonBorde).apply { text = "▶"; setOnClickListener { mes = mes.plusMonths(1); pintar() } }
        fila.addView(ant); fila.addView(numero); fila.addView(ir); fila.addView(sig)
        raiz.addView(fila)

        titulo = TextView(this).apply { textSize = 24f; gravity = Gravity.CENTER; setPadding(0, 24, 0, 24); typeface = android.graphics.Typeface.SERIF; setTextColor(getColor(R.color.dorado)) }
        raiz.addView(titulo)
        grilla = GridLayout(this).apply { columnCount = 7 }
        raiz.addView(grilla)
        setContentView(android.widget.ScrollView(this).apply { addView(raiz) })
        Marco.aplicar(this)
        pintar()
    }

    private fun pintar() {
        val loc = Locale("es", "CO")
        titulo.text = "${mes.month.getDisplayName(TextStyle.FULL, loc).replaceFirstChar { it.uppercase() }} ${mes.year}"
        grilla.removeAllViews()
        val db = Db(this)
        val ancho = (resources.displayMetrics.widthPixels - 48) / 7
        listOf("L", "M", "M", "J", "V", "S", "D").forEach { grilla.addView(celda(it, ancho, 0).apply { setTextColor(getColor(R.color.dorado)); textSize = 12f }) }
        repeat(mes.atDay(1).dayOfWeek.value - 1) { grilla.addView(celda("", ancho, 0)) }
        val hoy = LocalDate.now()
        for (d in 1..mes.lengthOfMonth()) {
            val fecha = mes.atDay(d)
            val n = db.delDia(fecha.toString()).count { it.estado != Cita.CANCELADA }
            val v = celda(if (n > 0) "$d\n● $n" else "$d", ancho, 0)
            if (n > 0) { v.setBackgroundResource(R.drawable.dia_con_citas); v.setTextColor(getColor(R.color.dorado_claro)) }
            if (fecha == hoy) { v.setTypeface(null, android.graphics.Typeface.BOLD); v.setTextColor(getColor(R.color.dorado)) }
            v.setOnClickListener { setResult(RESULT_OK, Intent().putExtra("fecha", fecha.toString())); finish() }
            grilla.addView(v)
        }
    }

    private fun celda(t: String, ancho: Int, fondo: Int) = TextView(this).apply {
        text = t; gravity = Gravity.CENTER; minHeight = ancho
        layoutParams = GridLayout.LayoutParams().apply { width = ancho - 6; setMargins(3, 3, 3, 3) }
        if (fondo != 0) setBackgroundColor(fondo)
    }
}
