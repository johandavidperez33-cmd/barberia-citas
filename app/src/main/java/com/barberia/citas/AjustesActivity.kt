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

/** ⚙️ Ajustes: conexión con el bot de WhatsApp de la barbería, tiempos y los mensajes que manda el bot. */
class AjustesActivity : Activity() {

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        title = "Ajustes"
        val a = Ajustes(this)
        val raiz = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(32, 24, 32, 24) }
        val dp = resources.displayMetrics.density
        /** 📂 Categoría plegable: un título que al tocarlo abre o cierra sus opciones. */
        fun categoria(titulo: String): LinearLayout {
            val caja = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL; visibility = android.view.View.GONE
                setPadding((6 * dp).toInt(), 0, (6 * dp).toInt(), (12 * dp).toInt())
            }
            val cab = TextView(this).apply {
                text = "▸  $titulo"; textSize = 16f; setTextColor(getColor(R.color.dorado))
                typeface = android.graphics.Typeface.create("serif", android.graphics.Typeface.BOLD)
                setBackgroundResource(R.drawable.tarjeta)
                setPadding((16 * dp).toInt(), (16 * dp).toInt(), (16 * dp).toInt(), (16 * dp).toInt())
                layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
                    .apply { topMargin = (10 * dp).toInt() }
                setOnClickListener {
                    val abrir = caja.visibility != android.view.View.VISIBLE
                    caja.visibility = if (abrir) android.view.View.VISIBLE else android.view.View.GONE
                    text = (if (abrir) "▾  " else "▸  ") + titulo
                }
            }
            raiz.addView(cab); raiz.addView(caja)
            return caja
        }
        val catWhats = categoria("🤖 WhatsApp y bot")
        val catTiempos = categoria("⏱️ Tiempos")
        val catMensajes = categoria("💬 Mensajes a clientes")
        val catActivos = categoria("✅ Mensajes activos")
        val catAuto = categoria("🤖 Respuestas automáticas")
        val catApp = categoria("🔄 Actualización")
        /** Dónde se van poniendo las opciones (la categoría actual). */
        var destino: LinearLayout = catWhats
        fun etiqueta(t: String) = destino.addView(TextView(this).apply { text = t; setPadding(0, 28, 0, 6); textSize = 14f; setTextColor(getColor(R.color.dorado_claro)) })
        fun campo(v: String, tipo: Int = InputType.TYPE_CLASS_TEXT) =
            EditText(this).apply { setText(v); inputType = tipo }.also { destino.addView(it) }

        etiqueta("🤖 Dirección del bot de la barbería")
        val servidor = campo(a.servidor, InputType.TYPE_TEXT_VARIATION_URI)
        etiqueta("🔑 Clave del bot de la barbería. Vacía = se usa SMS")
        val clave = campo(a.clave, InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD)
        etiqueta("📱 WhatsApp de la barbería (con 57, ej: 573001234567)")
        val numBarberia = campo("", InputType.TYPE_CLASS_PHONE)
        val estado = TextView(this).also { destino.addView(it) }
        fun hilo(tarea: () -> String) = Thread {
            val r = try { tarea() } catch (e: Exception) { "❌ ${e.message}" }
            runOnUiThread { estado.text = r }
        }.start()
        destino = catTiempos
        etiqueta("⏱️ Minutos de espera antes de cancelar")
        val tol = campo("${a.tolerancia}", InputType.TYPE_CLASS_NUMBER)
        etiqueta("⏰ Recordatorio: minutos antes de la cita (0 = no mandar)")
        val rec = campo("${a.recordatorio}", InputType.TYPE_CLASS_NUMBER)
        val multilinea = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE

        /** Botón "💾 Guardar" debajo de cada mensaje: guarda solo ese texto. alBot = también lo manda al bot. */
        fun botonGuardar(alBot: Boolean = false, guardarTexto: () -> Unit) {
            destino.addView(Button(this, null, 0, R.style.BotonBorde).apply {
                text = "💾 Guardar"
                tag = "guardar_mensaje"
                textSize = 14f
                minHeight = 0
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT, (40 * resources.displayMetrics.density).toInt(),
                ).apply { gravity = android.view.Gravity.END; topMargin = (4 * resources.displayMetrics.density).toInt() }
                setOnClickListener {
                    guardarTexto()
                    if (!alBot) { Toast.makeText(context, "✅ Mensaje guardado", Toast.LENGTH_SHORT).show(); return@setOnClickListener }
                    val app = applicationContext
                    Thread {
                        val r = try { Envio.guardarTextos(a); "✅ Mensaje guardado (también en el bot)" }
                        catch (e: Exception) { "Guardado en el celular. El bot no lo recibió: ${e.message}" }
                        runOnUiThread { Toast.makeText(app, r, Toast.LENGTH_LONG).show() }
                    }.start()
                }
            })
        }
        destino = catMensajes
        etiqueta("✅ Mensaje de cita agendada")
        val tAge = campo(a.textoAgendada, multilinea)
        botonGuardar { a.textoAgendada = tAge.text.toString().ifBlank { Ajustes.AGENDADA } }
        etiqueta("❌ Mensaje de cita cancelada\nPuedes usar {cliente} {servicio} {fecha} {hora}")
        val tCan = campo(a.textoCancelada, multilinea)
        botonGuardar { a.textoCancelada = tCan.text.toString().ifBlank { Ajustes.CANCELADA } }
        etiqueta("⏰ Mensaje de recordatorio")
        val tRec = campo(a.textoRecordatorio, multilinea)
        botonGuardar { a.textoRecordatorio = tRec.text.toString().ifBlank { Ajustes.RECORDATORIO } }

        destino = catActivos
        etiqueta("Apaga los que no quieras")
        val interruptores = listOf(
            Ajustes.AGENDADA_ON to "Cita agendada", Ajustes.RECORDATORIO_ON to "Recordatorio",
            Ajustes.CANCELADA_ON to "Cita cancelada", Ajustes.PRECIOS_ON to "Precios (respuesta automática)",
            Ajustes.HORARIOS_ON to "Horarios (respuesta automática)",
        ).map { (clave, nombre) ->
            val auto = clave == Ajustes.PRECIOS_ON || clave == Ajustes.HORARIOS_ON
            clave to android.widget.Switch(this).apply {
                text = if (auto) "Responder $nombre".replace(" (respuesta automática)", "") else nombre
                isChecked = a.activo(clave); textSize = 16f
                setPadding(0, (8 * dp).toInt(), 0, (8 * dp).toInt())
                // Se aplica al instante: no hace falta tocar Guardar
                setOnCheckedChangeListener { _, on ->
                    a.activar(clave, on)
                    if (!auto) return@setOnCheckedChangeListener
                    val app = applicationContext
                    Thread {
                        val r = try { Envio.guardarTextos(a); if (on) "✅ $nombre: encendido" else "⛔ $nombre: apagado" }
                        catch (e: Exception) { "Guardado en el celular. El bot no lo recibió: ${e.message}" }
                        runOnUiThread { Toast.makeText(app, r, Toast.LENGTH_SHORT).show() }
                    }.start()
                }
            }.also { (if (auto) catAuto else destino).addView(it) }
        }
        destino = catAuto
        etiqueta("El bot contesta solo cuando el cliente escribe")
        etiqueta("💲 Precios (cuando escriben \"precios\", \"cuánto\"…)")
        val tPre = campo(a.textoPrecios, multilinea)
        botonGuardar(alBot = true) { a.textoPrecios = tPre.text.toString().ifBlank { Ajustes.PRECIOS } }
        etiqueta("🕒 Horarios (cuando escriben \"horarios\", \"abren\"…)")
        val tHor = campo(a.textoHorarios, multilinea)
        botonGuardar(alBot = true) { a.textoHorarios = tHor.text.toString().ifBlank { Ajustes.HORARIOS } }

        fun guardar() {
            interruptores.forEach { (clave, sw) -> a.activar(clave, sw.isChecked) }
            a.servidor = servidor.text.toString()
            a.clave = clave.text.toString()
            a.tolerancia = tol.text.toString().toLongOrNull()?.coerceIn(1, 240) ?: 15
            a.recordatorio = rec.text.toString().toLongOrNull()?.coerceIn(0, 1440) ?: 60
            a.textoPrecios = tPre.text.toString().ifBlank { Ajustes.PRECIOS }
            a.textoHorarios = tHor.text.toString().ifBlank { Ajustes.HORARIOS }
            a.textoAgendada = tAge.text.toString().ifBlank { Ajustes.AGENDADA }
            a.textoCancelada = tCan.text.toString().ifBlank { Ajustes.CANCELADA }
            a.textoRecordatorio = tRec.text.toString().ifBlank { Ajustes.RECORDATORIO }
        }

        destino = catWhats
        destino.addView(Button(this).apply {
            text = "🔗 Pedir código de vinculación"
            setOnClickListener {
                guardar()
                val n = Bot.numeroWhatsApp(numBarberia.text.toString())
                estado.text = "⏳ Pidiendo el código (hasta 45 segundos)…"
                hilo {
                    val c = Envio.pedirCodigo(a, n)
                    "🔑 Código: $c\n\nEn el WhatsApp de la barbería: ⋮ → Dispositivos vinculados → Vincular un dispositivo → " +
                        "Vincular con número de teléfono, y escribe el código."
                }
            }
        })
        destino.addView(Button(this).apply {
            text = "📶 ¿Está conectado?"
            setOnClickListener {
                guardar()
                hilo {
                    val e = Envio.estado(a)
                    if (e.optBoolean("conectado")) "✅ Conectado: ${e.optString("numero")}\n📇 Nombres de la agenda de WhatsApp: ${e.optInt("contactos")}" +
                        e.optString("agenda").let { if (it.isNotBlank()) " ($it)" else "" }
                    else "❌ No conectado${e.optString("numero").let { if (it.isNotEmpty()) " ($it)" else "" }}"
                }
            }
        })
        etiqueta("🧪 Probar el bot: número que recibe la prueba")
        val prueba = campo("", InputType.TYPE_CLASS_PHONE)
        destino.addView(Button(this).apply {
            text = "Enviar mensaje de prueba por WhatsApp"
            setOnClickListener {
                guardar()
                val num = Bot.numeroWhatsApp(prueba.text.toString())
                Thread {
                    val r = try { Envio.porWhatsApp(a, num, "✅ Prueba de Barber Camaleón: el bot está conectado. 💈"); "✅ Enviado" }
                    catch (e: Exception) { "❌ No se pudo: ${e.message}" }
                    runOnUiThread { Toast.makeText(this@AjustesActivity, r, Toast.LENGTH_LONG).show() }
                }.start()
            }
        })
        destino = catApp
        destino.addView(Button(this).apply {
            text = "🔄 Buscar actualización (versión ${packageManager.getPackageInfo(packageName, 0).versionName})"
            setOnClickListener { Actualizador.revisar(this@AjustesActivity, avisarSiNoHay = true) }
        })
        raiz.addView(Button(this).apply {
            text = "💾 Guardar"
            setOnClickListener {
                guardar()
                val app = applicationContext
                Thread {
                    // Las respuestas automáticas viven en el bot: se le mandan al guardar
                    val r = try { Envio.guardarTextos(a); "✅ Guardado (también en el bot)" }
                    catch (e: Exception) { "Guardado en el celular. El bot no recibió los textos: ${e.message}" }
                    runOnUiThread { Toast.makeText(app, r, Toast.LENGTH_LONG).show() }
                }.start()
                finish()
            }
        })
        // Separación entre los botones (antes quedaban pegados)
        val sep = (12 * resources.displayMetrics.density).toInt()
        for (grupo in listOf(raiz, catWhats, catTiempos, catMensajes, catActivos, catAuto, catApp)) for (i in 0 until grupo.childCount) {
            val v = grupo.getChildAt(i)
            if (v is Button && v.tag != "guardar_mensaje") v.layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT,
            ).apply { topMargin = sep }
        }
        setContentView(ScrollView(this).apply { addView(raiz) })
        Marco.aplicar(this)
    }
}
