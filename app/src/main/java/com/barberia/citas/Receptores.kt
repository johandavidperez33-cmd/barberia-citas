package com.barberia.citas

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import java.time.LocalDate

/** Llega cuando vence la tolerancia de una cita. */
class RevisarCitaReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        val id = intent.getLongExtra("id", -1)
        if (id <= 0) return
        val fin = goAsync() // usa internet: se hace en un hilo aparte
        Thread {
            try {
                when (intent.action) { Bot.RECORDAR -> Bot.recordar(ctx, id); Bot.AHORA -> Bot.actualizarWidget(ctx); else -> Bot.revisar(ctx, id) }
            } finally { fin.finish() }
        }.start()
    }
}

/** Al prender el celular, vuelve a programar las citas pendientes. */
class InicioReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED) return
        AvisoActualizacion.programar(ctx)
        Db(ctx).pendientesDesde(LocalDate.now().minusDays(1).toString()).forEach { Bot.programar(ctx, it, revisarSiYaPaso = true) }
        Bot.actualizarWidget(ctx)
    }
}
