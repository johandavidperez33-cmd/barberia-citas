package com.barberia.citas

import android.app.Activity
import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.os.Bundle
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.EditText
import android.widget.Spinner
import android.widget.Toast
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

/** Formulario para agendar (por fecha y hora). */
class NuevaCitaActivity : Activity() {

    private var fecha: LocalDate = LocalDate.now()
    private var hora: LocalTime = LocalTime.now().plusHours(1).withMinute(0).withSecond(0).withNano(0)

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        setContentView(R.layout.activity_nueva)
        Marco.aplicar(this)
        // A las 11 p. m. la hora sugerida pasa a las 12 a. m.: entonces la fecha es mañana
        if (hora.hour == 0) fecha = fecha.plusDays(1)
        intent.getStringExtra("fecha")?.let { fecha = LocalDate.parse(it) }

        val servicios = resources.getStringArray(R.array.servicios)
        findViewById<Spinner>(R.id.spServicio).adapter =
            ArrayAdapter(this, R.layout.item_servicio, servicios)

        val btnFecha = findViewById<Button>(R.id.btnFecha)
        val btnHora = findViewById<Button>(R.id.btnHora)
        fun pintar() { btnFecha.text = "📅  $fecha"; btnHora.text = "🕒  ${Cita.hora12(hora.toString().take(5))}" }
        pintar()
        btnFecha.setOnClickListener {
            DatePickerDialog(this, { _, y, m, d -> fecha = LocalDate.of(y, m + 1, d); pintar() },
                fecha.year, fecha.monthValue - 1, fecha.dayOfMonth).show()
        }
        btnHora.setOnClickListener {
            TimePickerDialog(this, { _, h, mi -> hora = LocalTime.of(h, mi); pintar() },
                hora.hour, hora.minute, false).show()
        }
        findViewById<Button>(R.id.btnGuardar).setOnClickListener { guardar() }
        // 💬 Elegir al cliente de los chats recientes del WhatsApp de la barbería (aunque no esté en contactos)
        findViewById<Button>(R.id.btnChats).setOnClickListener { elegirDeWhatsApp() }
    }

    override fun onRequestPermissionsResult(code: Int, permisos: Array<out String>, res: IntArray) {
        super.onRequestPermissionsResult(code, permisos, res)
        if (code == 7) elegirDeWhatsApp(pedirPermiso = false)
    }

    /** Agenda del celular: últimos 10 dígitos del número → nombre guardado. Se arma una vez por lista. */
    private var agenda: Map<String, String>? = null
    private fun leerAgenda(): Map<String, String> {
        agenda?.let { return it }
        val m = HashMap<String, String>()
        if (checkSelfPermission(android.Manifest.permission.READ_CONTACTS) == android.content.pm.PackageManager.PERMISSION_GRANTED) try {
            contentResolver.query(android.provider.ContactsContract.CommonDataKinds.Phone.CONTENT_URI, arrayOf("data1", "data4", "display_name"), null, null, null)?.use {
                while (it.moveToNext()) {
                    val nombre = it.getString(2) ?: ""
                    if (nombre.isNotBlank()) for (col in 0..1) {
                        val d = (it.getString(col) ?: "").filter { ch -> ch.isDigit() }
                        if (d.length >= 7) m.putIfAbsent(d.takeLast(10), nombre)
                    }
                }
            }
        } catch (_: Exception) { }
        return m.also { agenda = it }
    }

    /** Nombre con el que está guardado el número en el celular ("" si no está). */
    private fun nombreEnContactos(numero: String): String {
        val d = numero.filter { it.isDigit() }
        return if (d.length < 7) "" else leerAgenda()[d.takeLast(10)] ?: ""
    }

    private fun elegirDeWhatsApp(pedirPermiso: Boolean = true) {
        val a = Ajustes(this)
        if (a.clave.isBlank()) return aviso("Primero conecta el bot en ⚙️ Ajustes")
        // Para mostrar el nombre con el que tienes guardada a la persona en tus contactos
        if (pedirPermiso && checkSelfPermission(android.Manifest.permission.READ_CONTACTS) != android.content.pm.PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(android.Manifest.permission.READ_CONTACTS), 7)
            return // al responder el permiso se vuelve a abrir la lista (ver onRequestPermissionsResult)
        }
        agenda = null // se vuelve a leer la agenda (por si agregaste a alguien)
        aviso("Buscando chats…")
        Thread {
            val lista = try { Envio.chats(a) } catch (e: Exception) { null }
            runOnUiThread {
                if (lista == null) return@runOnUiThread aviso("No se pudo leer el WhatsApp. ¿Está conectado el bot?")
                if (lista.length() == 0) return@runOnUiThread aviso("Todavía no hay chats. Aparecen cuando te escriben.")
                // Solo chats privados: nunca grupos
                val chats = (0 until lista.length()).map { lista.getJSONObject(it) }
                    .filter { Regex("@(s\\.whatsapp\\.net|lid)$").containsMatchIn(it.optString("jid")) }
                if (chats.isEmpty()) return@runOnUiThread aviso("Todavía no hay chats. Aparecen cuando te escriben.")
                // Nombre guardado: el de la agenda de WhatsApp o, si no, el de los contactos del celular
                val guardados = chats.map { c -> c.optString("guardado").ifBlank { nombreEnContactos(c.optString("numero")) } }
                val textos = chats.mapIndexed { i, c ->
                    val num = c.optString("numero").let { if (it.isNotBlank()) "+$it" else "" }
                    val g = guardados[i]
                    val linea = when {
                        g.isNotBlank() -> "👤 $g" + if (num.isNotBlank()) " · $num" else ""
                        num.isNotBlank() -> "📵 No agregado · $num"
                        else -> "📵 No agregado · ${c.optString("nombre").ifBlank { "número oculto" }}"
                    }
                    "$linea\n“${c.optString("texto").take(50)}”"
                }.toTypedArray()
                android.app.AlertDialog.Builder(this).setTitle(
                    if (checkSelfPermission(android.Manifest.permission.READ_CONTACTS) != android.content.pm.PackageManager.PERMISSION_GRANTED)
                        "💬 Chats (⚠️ sin permiso de contactos)" else "💬 Chats · ${leerAgenda().size} contactos").setItems(textos) { _, i ->
                    val c = chats[i]
                    // Si WhatsApp oculta el número, se guarda el chat (sirve igual para mandarle los mensajes)
                    findViewById<EditText>(R.id.edTelefono).setText(c.optString("numero").ifBlank { c.optString("jid") })
                    val nombre = findViewById<EditText>(R.id.edCliente)
                    if (nombre.text.isBlank() && guardados[i].isNotBlank()) nombre.setText(guardados[i])
                }.show()
            }
        }.start()
    }


    private fun guardar() {
        val cliente = findViewById<EditText>(R.id.edCliente).text.toString().trim()
        val tel = findViewById<EditText>(R.id.edTelefono).text.toString().trim()
        val servicio = findViewById<Spinner>(R.id.spServicio).selectedItem?.toString() ?: ""
        if (cliente.isEmpty()) return aviso("Escribe el nombre del cliente")
        if (tel.count { it.isDigit() } < 7) return aviso("Escribe un teléfono válido")
        if (LocalDateTime.of(fecha, hora).isBefore(LocalDateTime.now())) return aviso("Esa fecha y hora ya pasó")

        val db = Db(this)
        val h = hora.toString().take(5)
        if (db.ocupada(fecha.toString(), h)) return aviso("Ya hay una cita a esa hora")

        val c = Cita(cliente = cliente, telefono = tel, servicio = servicio, fecha = fecha.toString(), hora = h)
        val id = db.guardar(c)
        Bot.programar(this, c.copy(id = id))
        val texto = Ajustes.llenar(Ajustes(this).textoAgendada, c)
        val app = applicationContext
        if (Ajustes(this).activo(Ajustes.AGENDADA_ON)) {
            Thread { Envio.enviar(app, tel, texto) }.start() // aviso de "cita agendada" al cliente
        }
        Bot.actualizarWidget(this)
        aviso("✅ Cita agendada")
        finish()
    }

    private fun aviso(t: String) { Toast.makeText(this, t, Toast.LENGTH_SHORT).show() }
}
