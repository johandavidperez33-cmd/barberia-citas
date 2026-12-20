package com.barberia.citas

import android.Manifest
import android.app.Activity
import android.app.AlarmManager
import android.app.AlertDialog
import android.app.DatePickerDialog
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.View
import android.view.ViewGroup
import android.widget.BaseAdapter
import android.widget.Button
import android.widget.ListView
import android.widget.TextView
import android.widget.Toast
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Pantalla principal: citas del día elegido. */
class MainActivity : Activity() {

    private lateinit var db: Db
    private var dia: LocalDate = LocalDate.now()
    private var citas: List<Cita> = emptyList()
    private val formato = DateTimeFormatter.ofPattern("EEEE d 'de' MMMM", Locale("es", "CO"))

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        setContentView(R.layout.activity_main)
        Marco.aplicar(this)
        db = Db(this)

        findViewById<Button>(R.id.btnAnterior).setOnClickListener { dia = dia.minusDays(1); cargar() }
        findViewById<Button>(R.id.btnSiguiente).setOnClickListener { dia = dia.plusDays(1); cargar() }
        findViewById<TextView>(R.id.txtDia).setOnClickListener {
            DatePickerDialog(this, { _, y, m, d -> dia = LocalDate.of(y, m + 1, d); cargar() },
                dia.year, dia.monthValue - 1, dia.dayOfMonth).show()
        }
        findViewById<Button>(R.id.btnNueva).setOnClickListener {
            startActivity(Intent(this, NuevaCitaActivity::class.java).putExtra("fecha", dia.toString()))
        }
        findViewById<Button>(R.id.btnMes).setOnClickListener {
            startActivityForResult(Intent(this, MesActivity::class.java).putExtra("fecha", dia.toString()), 7)
        }
        findViewById<Button>(R.id.btnAjustes).setOnClickListener { startActivity(Intent(this, AjustesActivity::class.java)) }
        findViewById<ListView>(R.id.lista).setOnItemClickListener { _, _, pos, _ -> opciones(citas[pos]) }
        pedirPermisos()
        Actualizador.revisar(this)
        AvisoActualizacion.programar(this)
    }

    override fun onActivityResult(req: Int, res: Int, data: Intent?) {
        super.onActivityResult(req, res, data)
        data?.getStringExtra("fecha")?.let { dia = LocalDate.parse(it) }
    }

    override fun onResume() { super.onResume(); cargar() }

    private fun cargar() {
        citas = db.delDia(dia.toString())
        val hoy = if (dia == LocalDate.now()) "Hoy · " else ""
        findViewById<TextView>(R.id.txtDia).text = hoy + dia.format(formato).replaceFirstChar { it.uppercase() }
        val pend = citas.count { it.estado == Cita.PENDIENTE }
        findViewById<TextView>(R.id.txtResumen).text = "✦  ${citas.size} citas  ·  $pend pendientes"
        findViewById<ListView>(R.id.lista).adapter = Adaptador()
        Bot.actualizarWidget(this)
    }

    private fun opciones(c: Cita) {
        val ops = arrayOf("✅ Llegó", "❌ Cancelar y avisarle", "⏰ Mandarle recordatorio", "🗑️ Borrar")
        AlertDialog.Builder(this).setTitle("${c.hora12} · ${c.cliente}").setItems(ops) { _, i ->
            when (i) {
                0 -> { db.cambiarEstado(c.id, Cita.LLEGO); Bot.quitar(this, c.id) }
                1 -> { db.cambiarEstado(c.id, Cita.CANCELADA); Bot.quitar(this, c.id); mandar(c, Bot.mensajeCancelada(this, c)) }
                2 -> mandar(c, Bot.mensajeRecordatorio(this, c))
                3 -> { db.borrar(c.id); Bot.quitar(this, c.id) }
            }
            cargar()
        }.show()
    }

    /** Pregunta antes de cancelar; si se confirma, avisa al cliente (si el mensaje de cancelada está activo). */
    private fun cancelar(c: Cita) {
        AlertDialog.Builder(this).setTitle("¿Cancelar la cita?")
            .setMessage("${c.cliente} · ${c.hora12}")
            .setPositiveButton("Sí, cancelar") { _, _ ->
                db.cambiarEstado(c.id, Cita.CANCELADA); Bot.quitar(this, c.id)
                if (Ajustes(this).activo(Ajustes.CANCELADA_ON)) mandar(c, Bot.mensajeCancelada(this, c))
                cargar()
            }
            .setNegativeButton("No", null).show()
    }

    /** Lo manda el bot (WhatsApp de la barbería o SMS); si no se puede, abre WhatsApp con el texto listo. */
    private fun mandar(c: Cita, texto: String) {
        Thread {
            val como = Envio.enviar(this, c.telefono, texto)
            runOnUiThread {
                if (como != null) Toast.makeText(this, "✅ Enviado por $como", Toast.LENGTH_SHORT).show()
                else abrir(Bot.intentWhatsApp(c, texto))
            }
        }.start()
    }

    private fun abrir(i: Intent) = try { startActivity(i) } catch (e: Exception) {
        AlertDialog.Builder(this).setMessage("No se pudo abrir WhatsApp.").show()
    }

    private fun pedirPermisos() {
        val faltan = mutableListOf(Manifest.permission.SEND_SMS)
        if (Build.VERSION.SDK_INT >= 33) faltan.add(Manifest.permission.POST_NOTIFICATIONS)
        val pedir = faltan.filter { checkSelfPermission(it) != android.content.pm.PackageManager.PERMISSION_GRANTED }
        if (pedir.isNotEmpty()) requestPermissions(pedir.toTypedArray(), 1)
        if (Build.VERSION.SDK_INT >= 31 && !getSystemService(AlarmManager::class.java).canScheduleExactAlarms()) {
            try {
                startActivity(Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:$packageName")))
            } catch (_: Exception) {}
        }
    }

    inner class Adaptador : BaseAdapter() {
        override fun getCount() = citas.size
        override fun getItem(p: Int) = citas[p]
        override fun getItemId(p: Int) = citas[p].id
        override fun getView(p: Int, v: View?, parent: ViewGroup): View {
            val vista = v ?: layoutInflater.inflate(R.layout.item_cita, parent, false)
            val c = citas[p]
            vista.findViewById<TextView>(R.id.itemHora).text = c.hora12.replace(" ", "\n").replace("\nm.", " m.")
            // Botones rápidos: ✓ llegó / ✕ cancelar (solo si la cita está pendiente)
            val pendiente = c.estado == Cita.PENDIENTE
            vista.findViewById<View>(R.id.itemBotones).visibility = if (pendiente) View.VISIBLE else View.GONE
            vista.findViewById<TextView>(R.id.itemEstado).visibility = if (pendiente) View.GONE else View.VISIBLE
            vista.findViewById<Button>(R.id.itemLlego).setOnClickListener {
                db.cambiarEstado(c.id, Cita.LLEGO); Bot.quitar(this@MainActivity, c.id); cargar()
            }
            vista.findViewById<Button>(R.id.itemCancelar).setOnClickListener { cancelar(c) }
            vista.findViewById<TextView>(R.id.itemCliente).text = c.cliente
            vista.findViewById<TextView>(R.id.itemDetalle).text = "${c.servicio} · ${c.telefono}"
            val estado = vista.findViewById<TextView>(R.id.itemEstado)
            estado.text = c.estado.replaceFirstChar { it.uppercase() }
            estado.setTextColor(getColor(when (c.estado) {
                Cita.LLEGO -> R.color.verde
                Cita.CANCELADA -> R.color.rojo
                else -> R.color.dorado
            }))
            return vista
        }
    }
}
