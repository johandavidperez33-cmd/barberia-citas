package com.barberia.citas

import android.content.Context

/** Ajustes guardados en el celular (se cambian en la pantalla ⚙️ Ajustes). */
class Ajustes(ctx: Context) {
    private val p = ctx.getSharedPreferences("ajustes", Context.MODE_PRIVATE)

    var servidor: String
        get() = p.getString("servidor2", "http://162.35.44.231:8100")!!
        set(v) = p.edit().putString("servidor2", v.trim().trimEnd('/')).apply()
    var clave: String
        get() = p.getString("clave2", "")!!
        set(v) = p.edit().putString("clave2", v).apply()
    var tolerancia: Long
        get() = p.getLong("tolerancia", 15)
        set(v) = p.edit().putLong("tolerancia", v).apply()
    /** Minutos antes de la cita para el recordatorio (0 = no mandar). */
    var recordatorio: Long
        get() = p.getLong("recordatorio", 60)
        set(v) = p.edit().putLong("recordatorio", v).apply()
    var textoAgendada: String
        get() = p.getString("tAgendada", AGENDADA)!!
        set(v) = p.edit().putString("tAgendada", v).apply()
    var textoCancelada: String
        get() = p.getString("tCancelada", CANCELADA)!!
        set(v) = p.edit().putString("tCancelada", v).apply()
    var textoRecordatorio: String
        get() = p.getString("tRecordatorio", RECORDATORIO)!!
        set(v) = p.edit().putString("tRecordatorio", v).apply()

    companion object {
        const val AGENDADA = "Hola {cliente} ✅, tu cita de {servicio} quedó agendada para el {fecha} a las {hora}. " +
            "¡Te esperamos! 💈"
        const val CANCELADA = "Hola {cliente}, tu cita de {servicio} del {fecha} a las {hora} fue CANCELADA " +
            "porque no llegaste. Si quieres, escríbenos para agendar otra. 💈"
        const val RECORDATORIO = "Hola {cliente} 👋, te recordamos tu cita de {servicio} hoy {fecha} a las {hora}. " +
            "¡Te esperamos! 💈"

        fun llenar(plantilla: String, c: Cita) = plantilla
            .replace("{cliente}", c.cliente).replace("{servicio}", c.servicio)
            .replace("{fecha}", c.fecha).replace("{hora}", c.hora)
    }
}
