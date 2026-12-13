package com.barberia.citas

import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper

/** Una cita. fecha = "2026-12-13", hora = "14:30". */
data class Cita(
    val id: Long = 0,
    val cliente: String,
    val telefono: String,
    val servicio: String,
    val fecha: String,
    val hora: String,
    val estado: String = PENDIENTE,
) {
    /** Hora normal para mostrar: "14:30" → "2:30 p. m." (se guarda en formato de 24 h). */
    val hora12: String get() = Cita.hora12(hora)

    companion object {
        fun hora12(h: String): String = try {
            val t = java.time.LocalTime.parse(h)
            val hh = if (t.hour % 12 == 0) 12 else t.hour % 12
            "$hh:${"%02d".format(t.minute)} ${if (t.hour < 12) "a. m." else "p. m."}"
        } catch (e: Exception) { h }

        const val PENDIENTE = "pendiente"
        const val LLEGO = "llegó"
        const val CANCELADA = "cancelada"
    }
}

/** Base de datos local (todo queda en el celular). */
class Db(context: Context) : SQLiteOpenHelper(context, "citas.db", null, 1) {

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE citas (id INTEGER PRIMARY KEY AUTOINCREMENT, cliente TEXT, telefono TEXT, " +
                "servicio TEXT, fecha TEXT, hora TEXT, estado TEXT)"
        )
    }

    override fun onUpgrade(db: SQLiteDatabase, old: Int, new: Int) {}

    fun guardar(c: Cita): Long = writableDatabase.insert("citas", null, ContentValues().apply {
        put("cliente", c.cliente); put("telefono", c.telefono); put("servicio", c.servicio)
        put("fecha", c.fecha); put("hora", c.hora); put("estado", c.estado)
    })

    fun cambiarEstado(id: Long, estado: String) {
        writableDatabase.update("citas", ContentValues().apply { put("estado", estado) }, "id=?", arrayOf("$id"))
    }

    fun borrar(id: Long) { writableDatabase.delete("citas", "id=?", arrayOf("$id")) }

    fun buscar(id: Long): Cita? = lista("id=?", arrayOf("$id")).firstOrNull()

    fun delDia(fecha: String): List<Cita> = lista("fecha=?", arrayOf(fecha))

    fun ocupada(fecha: String, hora: String): Boolean =
        lista("fecha=? AND hora=? AND estado!=?", arrayOf(fecha, hora, Cita.CANCELADA)).isNotEmpty()

    fun pendientesDesde(fecha: String): List<Cita> =
        lista("fecha>=? AND estado=?", arrayOf(fecha, Cita.PENDIENTE))

    private fun lista(where: String, args: Array<String>): List<Cita> {
        val r = mutableListOf<Cita>()
        readableDatabase.query("citas", null, where, args, null, null, "fecha, hora").use { cur ->
            while (cur.moveToNext()) r.add(leer(cur))
        }
        return r
    }

    private fun leer(c: Cursor) = Cita(
        id = c.getLong(0), cliente = c.getString(1), telefono = c.getString(2),
        servicio = c.getString(3), fecha = c.getString(4), hora = c.getString(5), estado = c.getString(6),
    )
}
