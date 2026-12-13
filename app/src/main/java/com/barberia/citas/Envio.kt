package com.barberia.citas

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.telephony.SmsManager
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/**
 * Manda un mensaje al cliente. Primero por el WhatsApp de la barbería (bot aparte: carpeta servidor/,
 * rutas /mensaje, /codigo y /estado con la clave del bot).
 * Si no hay clave o falla, por SMS. NO llamar desde la pantalla (usa internet): llamar en un hilo aparte.
 */
object Envio {
    /** Devuelve cómo se mandó: "WhatsApp", "SMS" o null si no se pudo. */
    fun enviar(ctx: Context, telefono: String, texto: String): String? {
        val a = Ajustes(ctx)
        if (a.clave.isNotBlank()) {
            try { porWhatsApp(a, Bot.numeroWhatsApp(telefono), texto); return "WhatsApp" } catch (_: Exception) {}
        }
        return if (porSms(ctx, telefono, texto)) "SMS" else null
    }

    /** Lanza el error con el motivo (para el botón "Probar"). */
    fun porWhatsApp(a: Ajustes, numero: String, texto: String) {
        pedir("${a.servidor}/mensaje", JSONObject().put("numero", numero).put("texto", texto), a.clave)
    }

    /** Pide el código de vinculación para el WhatsApp de la barbería. */
    fun pedirCodigo(a: Ajustes, numero: String): String =
        pedir("${a.servidor}/codigo", JSONObject().put("numero", numero), a.clave).getString("codigo")

    /** Manda al bot las respuestas automáticas (precios y horarios) y si están activas. */
    fun guardarTextos(a: Ajustes) {
        pedir("${a.servidor}/textos", JSONObject()
            .put("precios", a.textoPrecios).put("horarios", a.textoHorarios)
            .put("preciosActivo", a.activo(Ajustes.PRECIOS_ON)).put("horariosActivo", a.activo(Ajustes.HORARIOS_ON)), a.clave)
    }

    /** Chats recientes del WhatsApp de la barbería (para elegir al cliente). */
    fun chats(a: Ajustes): org.json.JSONArray = pedir("${a.servidor}/chats", null, a.clave).optJSONArray("chats") ?: org.json.JSONArray()

    /** ¿Está conectado el WhatsApp de la barbería? */
    fun estado(a: Ajustes): JSONObject = pedir("${a.servidor}/estado", null, a.clave)

    private fun pedir(url: String, cuerpo: JSONObject?, token: String?): JSONObject {
        val con = URL(url).openConnection() as HttpURLConnection
        con.requestMethod = if (cuerpo != null) "POST" else "GET"
        con.connectTimeout = 15000
        con.readTimeout = 60000 // pedir el código puede tardar hasta 45 s
        con.setRequestProperty("Content-Type", "application/json")
        if (token != null) con.setRequestProperty("Authorization", "Bearer $token")
        if (cuerpo != null) {
            con.doOutput = true
            con.outputStream.use { it.write(cuerpo.toString().toByteArray()) }
        }
        val codigo = con.responseCode
        val texto = (if (codigo in 200..299) con.inputStream else con.errorStream)
            ?.bufferedReader()?.use { it.readText() } ?: "{}"
        val json = try { JSONObject(texto) } catch (_: Exception) { JSONObject() }
        if (codigo !in 200..299) throw IllegalStateException(json.optString("error", "error $codigo"))
        return json
    }

    private fun porSms(ctx: Context, telefono: String, texto: String): Boolean {
        if (ctx.checkSelfPermission(Manifest.permission.SEND_SMS) != PackageManager.PERMISSION_GRANTED) return false
        return try {
            val sm = ctx.getSystemService(SmsManager::class.java)
            sm.sendMultipartTextMessage(telefono, null, sm.divideMessage(texto), null, null)
            true
        } catch (_: Exception) { false }
    }
}
