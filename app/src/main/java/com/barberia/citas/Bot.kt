package com.barberia.citas

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.telephony.SmsManager
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId

/**
 * El "minibot": revisa cada cita cuando pasa su hora + tolerancia.
 * Si sigue pendiente (no se marcó "llegó"), la cancela y avisa al cliente.
 */
object Bot {
    const val TOLERANCIA_MIN = 15L
    private const val CANAL = "citas"

    fun mensajeCancelada(c: Cita) =
        "Hola ${c.cliente}, tu cita de ${c.servicio} del ${c.fecha} a las ${c.hora} fue CANCELADA " +
            "porque no llegaste. Si quieres, escríbenos para agendar otra. 💈"

    /** Programa la revisión de una cita. */
    fun programar(ctx: Context, c: Cita, revisarSiYaPaso: Boolean = false) {
        val cuando = LocalDateTime.of(LocalDate.parse(c.fecha), LocalTime.parse(c.hora))
            .plusMinutes(TOLERANCIA_MIN)
        var ms = cuando.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        if (ms < System.currentTimeMillis()) {
            if (!revisarSiYaPaso) return
            ms = System.currentTimeMillis() + 60_000 // el celular estaba apagado: revisa en 1 minuto
        }
        val am = ctx.getSystemService(AlarmManager::class.java)
        val pi = intentoRevision(ctx, c.id)
        if (am.canScheduleExactAlarms()) am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, ms, pi)
        else am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, ms, pi)
    }

    fun quitar(ctx: Context, id: Long) {
        ctx.getSystemService(AlarmManager::class.java).cancel(intentoRevision(ctx, id))
    }

    private fun intentoRevision(ctx: Context, id: Long): PendingIntent = PendingIntent.getBroadcast(
        ctx, id.toInt(),
        Intent(ctx, RevisarCitaReceiver::class.java).putExtra("id", id),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    /** Se llama cuando vence la tolerancia. */
    fun revisar(ctx: Context, id: Long) {
        val db = Db(ctx)
        val c = db.buscar(id) ?: return
        if (c.estado != Cita.PENDIENTE) return
        db.cambiarEstado(id, Cita.CANCELADA)
        val sms = enviarSms(ctx, c)
        notificar(ctx, c, sms)
        actualizarWidget(ctx)
    }

    /** SMS automático (si diste el permiso). */
    private fun enviarSms(ctx: Context, c: Cita): Boolean {
        if (ctx.checkSelfPermission(Manifest.permission.SEND_SMS) != PackageManager.PERMISSION_GRANTED) return false
        return try {
            val sm = ctx.getSystemService(SmsManager::class.java)
            sm.sendMultipartTextMessage(c.telefono, null, sm.divideMessage(mensajeCancelada(c)), null, null)
            true
        } catch (e: Exception) { false }
    }

    /** Número para WhatsApp: si tiene 10 dígitos le pone el 57 de Colombia. */
    fun numeroWhatsApp(tel: String): String {
        val d = tel.filter { it.isDigit() }
        return if (d.length == 10) "57$d" else d
    }

    fun intentWhatsApp(c: Cita, texto: String = mensajeCancelada(c)) = Intent(
        Intent.ACTION_VIEW,
        Uri.parse("https://wa.me/${numeroWhatsApp(c.telefono)}?text=${Uri.encode(texto)}"),
    ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    private fun notificar(ctx: Context, c: Cita, smsEnviado: Boolean) {
        val nm = ctx.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(CANAL, "Citas", NotificationManager.IMPORTANCE_HIGH))
        if (ctx.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return
        val wa = PendingIntent.getActivity(
            ctx, c.id.toInt(), intentWhatsApp(c),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val texto = if (smsEnviado) "Se le envió SMS de cita cancelada." else "Toca para avisarle por WhatsApp."
        val n = android.app.Notification.Builder(ctx, CANAL)
            .setSmallIcon(R.drawable.ic_tijeras)
            .setContentTitle("❌ ${c.cliente} no llegó (${c.hora})")
            .setContentText(texto)
            .setContentIntent(wa)
            .addAction(android.app.Notification.Action.Builder(null, "Enviar WhatsApp", wa).build())
            .setAutoCancel(true)
            .build()
        nm.notify(c.id.toInt(), n)
    }

    fun actualizarWidget(ctx: Context) {
        val am = AppWidgetManager.getInstance(ctx)
        val ids = am.getAppWidgetIds(ComponentName(ctx, CitasWidget::class.java))
        if (ids.isNotEmpty()) CitasWidget.pintar(ctx, am, ids)
    }
}
