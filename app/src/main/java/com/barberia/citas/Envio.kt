package com.barberia.citas

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.telephony.SmsManager
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/**
 * Manda un mensaje al cliente. Primero por WhatsApp con el bot Asuna (panel web: /api/login + /api/mensaje).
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
        val token = pedir("${a.servidor}/api/login", JSONObject().put("clave", a.clave), null).getString("token")
        pedir("${a.servidor}/api/mensaje", JSONObject().put("numero", numero).put("texto", texto), token)
    }

    private fun pedir(url: String, cuerpo: JSONObject, token: String?): JSONObject {
        val con = URL(url).openConnection() as HttpURLConnection
        con.requestMethod = "POST"
        con.connectTimeout = 15000
        con.readTimeout = 20000
        con.doOutput = true
        con.setRequestProperty("Content-Type", "application/json")
        if (token != null) con.setRequestProperty("Authorization", "Bearer $token")
        con.outputStream.use { it.write(cuerpo.toString().toByteArray()) }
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
