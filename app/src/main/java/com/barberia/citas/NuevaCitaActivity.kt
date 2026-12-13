package com.barberia.citas

import android.app.Activity
import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.content.Intent
import android.os.Bundle
import android.provider.ContactsContract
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
        intent.getStringExtra("fecha")?.let { fecha = LocalDate.parse(it) }

        val servicios = resources.getStringArray(R.array.servicios)
        findViewById<Spinner>(R.id.spServicio).adapter =
            ArrayAdapter(this, R.layout.item_servicio, servicios)

        val btnFecha = findViewById<Button>(R.id.btnFecha)
        val btnHora = findViewById<Button>(R.id.btnHora)
        fun pintar() { btnFecha.text = "📅  $fecha"; btnHora.text = "🕒  ${hora.toString().take(5)}" }
        pintar()
        btnFecha.setOnClickListener {
            DatePickerDialog(this, { _, y, m, d -> fecha = LocalDate.of(y, m + 1, d); pintar() },
                fecha.year, fecha.monthValue - 1, fecha.dayOfMonth).show()
        }
        btnHora.setOnClickListener {
            TimePickerDialog(this, { _, h, mi -> hora = LocalTime.of(h, mi); pintar() },
                hora.hour, hora.minute, true).show()
        }
        findViewById<Button>(R.id.btnGuardar).setOnClickListener { guardar() }
        // 📇 Elegir de los contactos (celular + Gmail; los de WhatsApp son los mismos). No necesita permiso.
        findViewById<Button>(R.id.btnContacto).setOnClickListener {
            try {
                startActivityForResult(Intent(Intent.ACTION_PICK, ContactsContract.CommonDataKinds.Phone.CONTENT_URI), ELEGIR_CONTACTO)
            } catch (e: Exception) { aviso("No se pudo abrir los contactos") }
        }
    }

    override fun onActivityResult(req: Int, res: Int, data: Intent?) {
        super.onActivityResult(req, res, data)
        val uri = data?.data
        if (req != ELEGIR_CONTACTO || res != RESULT_OK || uri == null) return
        try {
            contentResolver.query(uri, arrayOf(
                ContactsContract.CommonDataKinds.Phone.NUMBER, ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
            ), null, null, null)?.use { c ->
                if (!c.moveToFirst()) return
                findViewById<EditText>(R.id.edTelefono).setText(c.getString(0)?.filter { it.isDigit() || it == '+' } ?: "")
                val nombre = findViewById<EditText>(R.id.edCliente)
                if (nombre.text.isBlank()) nombre.setText(c.getString(1) ?: "")
            }
        } catch (e: Exception) { aviso("No se pudo leer el contacto") }
    }

    companion object { private const val ELEGIR_CONTACTO = 31 }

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
