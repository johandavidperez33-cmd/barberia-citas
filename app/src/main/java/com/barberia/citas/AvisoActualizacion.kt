package com.barberia.citas

import android.Manifest
import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import org.json.JSONObject

/** 🔔 Cada pocas horas revisa si hay versión nueva y, si la hay, manda una notificación. */
class AvisoActualizacion : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        val p = goAsync()
        Thread {
            try { revisar(ctx) } catch (_: Exception) { } finally { p.finish() }
        }.start()
    }

    companion object {
        private const val CANAL = "actualizaciones"

        /** Programa la revisión periódica (se llama al abrir la app y al prender el celular). */
        fun programar(ctx: Context) {
            val pi = PendingIntent.getBroadcast(ctx, 900, Intent(ctx, AvisoActualizacion::class.java),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
            ctx.getSystemService(AlarmManager::class.java).setInexactRepeating(
                AlarmManager.RTC, System.currentTimeMillis() + AlarmManager.INTERVAL_HOUR,
                3 * AlarmManager.INTERVAL_HOUR, pi)
        }

        private fun revisar(ctx: Context) {
            val txt = Actualizador.descargar(Actualizador.BASE + "version.json").inputStream.bufferedReader().use { it.readText() }
            val remota = JSONObject(txt)
            val version = remota.optInt("version", 0)
            if (version <= BuildConfig.VERSION_CODE) return
            val prefs = ctx.getSharedPreferences("ajustes", Context.MODE_PRIVATE)
            if (prefs.getInt("avisada", 0) >= version) return // ya se avisó de esta versión
            val nm = ctx.getSystemService(NotificationManager::class.java)
            nm.createNotificationChannel(NotificationChannel(CANAL, "Actualizaciones", NotificationManager.IMPORTANCE_DEFAULT))
            if (android.os.Build.VERSION.SDK_INT >= 33 && ctx.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return
            val abrir = PendingIntent.getActivity(ctx, 901,
                Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
            nm.notify(900, Notification.Builder(ctx, CANAL)
                .setSmallIcon(R.drawable.ic_tijeras)
                .setContentTitle("🔄 Nueva versión de Barber Camaleón")
                .setContentText("Toca para actualizar (versión ${remota.optString("nombre", version.toString())})")
                .setContentIntent(abrir).setAutoCancel(true).build())
            prefs.edit().putInt("avisada", version).apply()
        }
    }
}
