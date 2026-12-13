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
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId

/**
 * El "minibot":
 *  - Recordatorio: X minutos antes de la cita le escribe al cliente.
 *  - Cancelación: si pasa la hora + tolerancia y no se marcó "llegó", la cancela y le avisa.
 */
object Bot {
    private const val CANAL = "citas"
    const val REVISAR = "revisar"
    const val RECORDAR = "recordar"

    fun mensajeCancelada(ctx: Context, c: Cita) = Ajustes.llenar(Ajustes(ctx).textoCancelada, c)
    fun mensajeRecordatorio(ctx: Context, c: Cita) = Ajustes.llenar(Ajustes(ctx).textoRecordatorio, c)

    private fun momento(c: Cita) = LocalDateTime.of(LocalDate.parse(c.fecha), LocalTime.parse(c.hora))
    private fun ms(t: LocalDateTime) = t.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()

    /** Programa recordatorio y revisión de una cita. */
    fun programar(ctx: Context, c: Cita, revisarSiYaPaso: Boolean = false) {
        val a = Ajustes(ctx)
        val ahora = System.currentTimeMillis()
        if (a.recordatorio > 0 && a.activo(Ajustes.RECORDATORIO_ON)) {
            val r = ms(momento(c).minusMinutes(a.recordatorio))
            if (r > ahora) alarma(ctx, r, intento(ctx, c.id, RECORDAR))
        }
        var t = ms(momento(c).plusMinutes(a.tolerancia))
        if (t < ahora) {
            if (!revisarSiYaPaso) return
            t = ahora + 60_000 // el celular estaba apagado: revisa en 1 minuto
        }
        alarma(ctx, t, intento(ctx, c.id, REVISAR))
    }

    private fun alarma(ctx: Context, ms: Long, pi: PendingIntent) {
        val am = ctx.getSystemService(AlarmManager::class.java)
        if (am.canScheduleExactAlarms()) am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, ms, pi)
        else am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, ms, pi)
    }

    fun quitar(ctx: Context, id: Long) {
        val am = ctx.getSystemService(AlarmManager::class.java)
        am.cancel(intento(ctx, id, REVISAR)); am.cancel(intento(ctx, id, RECORDAR))
    }

    private fun intento(ctx: Context, id: Long, accion: String): PendingIntent = PendingIntent.getBroadcast(
        ctx, (id * 2 + if (accion == RECORDAR) 1 else 0).toInt(),
        Intent(ctx, RevisarCitaReceiver::class.java).setAction(accion).putExtra("id", id),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    /** Se llama cuando vence la tolerancia (en un hilo aparte: usa internet). */
    fun revisar(ctx: Context, id: Long) {
        val db = Db(ctx)
        val c = db.buscar(id) ?: return
        if (c.estado != Cita.PENDIENTE) return
        db.cambiarEstado(id, Cita.CANCELADA)
        actualizarWidget(ctx)
        // Mensaje de cancelada apagado en ⚙️: se cancela igual, pero sin escribirle al cliente
        val como = if (Ajustes(ctx).activo(Ajustes.CANCELADA_ON)) Envio.enviar(ctx, c.telefono, mensajeCancelada(ctx, c)) else null
        notificar(ctx, c, "❌ ${c.cliente} no llegó (${c.hora12})",
            if (como != null) "Se le avisó por $como." else "Toca para avisarle por WhatsApp.",
            mensajeCancelada(ctx, c))
    }

    /** Recordatorio antes de la cita (en un hilo aparte). */
    fun recordar(ctx: Context, id: Long) {
        val c = Db(ctx).buscar(id) ?: return
        if (c.estado != Cita.PENDIENTE || !Ajustes(ctx).activo(Ajustes.RECORDATORIO_ON)) return
        val como = Envio.enviar(ctx, c.telefono, mensajeRecordatorio(ctx, c))
        if (como == null) notificar(ctx, c, "⏰ Recordar a ${c.cliente} (${c.hora12})",
            "No se pudo enviar solo. Toca para mandarlo por WhatsApp.", mensajeRecordatorio(ctx, c))
    }

    /** Número para WhatsApp: si tiene 10 dígitos le pone el 57 de Colombia. */
    fun numeroWhatsApp(tel: String): String {
        if ("@" in tel) return tel.trim() // chat elegido de WhatsApp (ej: "123@lid"): se manda tal cual
        val d = tel.filter { it.isDigit() }
        return if (d.length == 10) "57$d" else d
    }

    fun intentWhatsApp(c: Cita, texto: String) = Intent(
        Intent.ACTION_VIEW,
        Uri.parse("https://wa.me/${numeroWhatsApp(c.telefono)}?text=${Uri.encode(texto)}"),
    ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    private fun notificar(ctx: Context, c: Cita, titulo: String, texto: String, mensaje: String) {
        val nm = ctx.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(CANAL, "Citas", NotificationManager.IMPORTANCE_HIGH))
        if (ctx.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return
        val wa = PendingIntent.getActivity(
            ctx, c.id.toInt(), intentWhatsApp(c, mensaje),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val n = android.app.Notification.Builder(ctx, CANAL)
            .setSmallIcon(R.drawable.ic_tijeras)
            .setContentTitle(titulo)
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
