package com.barberia.citas

import android.app.Activity
import android.os.Bundle
import android.text.InputType
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast

/** ⚙️ Ajustes: conexión con el bot de WhatsApp (Asuna), tiempos y los mensajes que manda el bot. */
class AjustesActivity : Activity() {

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        title = "Ajustes"
        val a = Ajustes(this)
        val raiz = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(32, 24, 32, 24) }
        fun etiqueta(t: String) = raiz.addView(TextView(this).apply { text = t; setPadding(0, 24, 0, 4); textSize = 15f })
        fun campo(v: String, tipo: Int = InputType.TYPE_CLASS_TEXT) =
            EditText(this).apply { setText(v); inputType = tipo }.also { raiz.addView(it) }

        etiqueta("🤖 Bot de WhatsApp (dirección del panel de Asuna)")
        val servidor = campo(a.servidor, InputType.TYPE_TEXT_VARIATION_URI)
        etiqueta("🔑 Contraseña del panel (la de #panelweb). Vacía = se usa SMS")
        val clave = campo(a.clave, InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD)
        etiqueta("⏱️ Minutos de espera antes de cancelar")
        val tol = campo("${a.tolerancia}", InputType.TYPE_CLASS_NUMBER)
        etiqueta("⏰ Recordatorio: minutos antes de la cita (0 = no mandar)")
        val rec = campo("${a.recordatorio}", InputType.TYPE_CLASS_NUMBER)
        val multilinea = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE
        etiqueta("❌ Mensaje de cita cancelada\nPuedes usar {cliente} {servicio} {fecha} {hora}")
        val tCan = campo(a.textoCancelada, multilinea)
        etiqueta("⏰ Mensaje de recordatorio")
        val tRec = campo(a.textoRecordatorio, multilinea)

        fun guardar() {
            a.servidor = servidor.text.toString()
            a.clave = clave.text.toString()
            a.tolerancia = tol.text.toString().toLongOrNull()?.coerceIn(1, 240) ?: 15
            a.recordatorio = rec.text.toString().toLongOrNull()?.coerceIn(0, 1440) ?: 60
            a.textoCancelada = tCan.text.toString().ifBlank { Ajustes.CANCELADA }
            a.textoRecordatorio = tRec.text.toString().ifBlank { Ajustes.RECORDATORIO }
        }

        raiz.addView(Button(this).apply {
            text = "💾 Guardar"
            setOnClickListener { guardar(); Toast.makeText(context, "Guardado", Toast.LENGTH_SHORT).show(); finish() }
        })
        etiqueta("🧪 Probar el bot: número que recibe la prueba")
        val prueba = campo("", InputType.TYPE_CLASS_PHONE)
        raiz.addView(Button(this).apply {
            text = "Enviar mensaje de prueba por WhatsApp"
            setOnClickListener {
                guardar()
                val num = Bot.numeroWhatsApp(prueba.text.toString())
                Thread {
                    val r = try { Envio.porWhatsApp(a, num, "✅ Prueba de Barbería Citas: el bot está conectado. 💈"); "✅ Enviado" }
                    catch (e: Exception) { "❌ No se pudo: ${e.message}" }
                    runOnUiThread { Toast.makeText(this@AjustesActivity, r, Toast.LENGTH_LONG).show() }
                }.start()
            }
        })
        raiz.addView(Button(this).apply {
            text = "🔄 Buscar actualización (versión ${packageManager.getPackageInfo(packageName, 0).versionName})"
            setOnClickListener { Actualizador.revisar(this@AjustesActivity, avisarSiNoHay = true) }
        })
        setContentView(ScrollView(this).apply { addView(raiz) })
    }
}
