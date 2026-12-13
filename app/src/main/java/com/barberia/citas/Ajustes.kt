package com.barberia.citas

import android.content.Context

/** Ajustes guardados en el celular (se cambian en la pantalla ⚙️ Ajustes). */
class Ajustes(ctx: Context) {
    private val p = ctx.getSharedPreferences("ajustes", Context.MODE_PRIVATE)

    var servidor: String
        get() = p.getString("servidor2", "https://barberia.64-205-78-51.sslip.io")!!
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
    // Cuáles mensajes están activos (se prenden y apagan en ⚙️)
    fun activo(clave: String) = p.getBoolean("activo_$clave", true)
    fun activar(clave: String, si: Boolean) = p.edit().putBoolean("activo_$clave", si).apply()
    var textoPrecios: String
        get() = p.getString("tPrecios", PRECIOS)!!
        set(v) = p.edit().putString("tPrecios", v).apply()
    var textoHorarios: String
        get() = p.getString("tHorarios", HORARIOS)!!
        set(v) = p.edit().putString("tHorarios", v).apply()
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
        // Respuestas automáticas del bot (cuando el cliente escribe "precios" u "horarios")
        const val AGENDADA_ON = "agendada"; const val RECORDATORIO_ON = "recordatorio"; const val CANCELADA_ON = "cancelada"
        const val PRECIOS_ON = "precios"; const val HORARIOS_ON = "horarios"
        const val PRECIOS = "💈 *Precios*\n• Corte: $15.000\n• Barba: $8.000\n• Corte + barba: $20.000\n• Cejas: $5.000"
        const val HORARIOS = "🕒 *Horarios*\nLunes a sábado: 9:00 a.m. – 8:00 p.m.\nDomingos: 9:00 a.m. – 2:00 p.m."
        const val AGENDADA = "Hola {cliente} ✅, tu cita de {servicio} quedó agendada para el {fecha} a las {hora}. " +
            "¡Te esperamos! 💈"
        const val CANCELADA = "Hola {cliente}, tu cita de {servicio} del {fecha} a las {hora} fue CANCELADA " +
            "porque no llegaste. Si quieres, escríbenos para agendar otra. 💈"
        const val RECORDATORIO = "Hola {cliente} 👋, te recordamos tu cita de {servicio} hoy {fecha} a las {hora}. " +
            "¡Te esperamos! 💈"

        fun llenar(plantilla: String, c: Cita) = plantilla
            .replace("{cliente}", c.cliente).replace("{servicio}", c.servicio)
            .replace("{fecha}", c.fecha).replace("{hora}", c.hora12)
    }
}
