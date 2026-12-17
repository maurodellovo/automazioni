package it.dellovo.automazioni

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Handler
import android.os.Looper

/**
 * All'orario della prossima sveglia ascolta se la sveglia sta davvero suonando:
 * un controllo ogni 3 secondi per al massimo 1 minuto, e si ferma al primo suono sentito.
 * Ogni controllo dura pochi millesimi di secondo: il consumo di batteria è trascurabile.
 */
class SvegliaReceiver : BroadcastReceiver() {
    companion object {
        private const val OGNI_MS = 3_000L
        private const val PER_MS = 60_000L
        private const val GIRO_MS = 8_000L // ogni ricevitore può lavorare solo qualche secondo: si procede a giri
    }

    override fun onReceive(ctx: Context, intent: Intent) {
        when (intent.action) {
            // all'orario della sveglia: ascolto con un servizio in primo piano (non risente di Doze)
            Azioni.SCATTA -> Azioni.programma(ctx) // residuo di versioni precedenti: non fa più nulla
            // metodo di riserva a giri, usato solo se il servizio non può partire
            Azioni.RICONTROLLA -> {
                val inizio = intent.getLongExtra("inizio", System.currentTimeMillis())
                val giro = System.currentTimeMillis()
                val fine = goAsync()
                val h = Handler(Looper.getMainLooper())
                fun ascolta() {
                    val adesso = System.currentTimeMillis()
                    when {
                        Azioni.svegliaSuona(ctx) -> { Azioni.svegliaSentita(ctx); fine.finish() }
                        adesso - inizio >= PER_MS -> { Azioni.nessunaSveglia(ctx); fine.finish() }
                        adesso - giro + OGNI_MS > GIRO_MS -> { Azioni.proseguiAscolto(ctx, inizio); fine.finish() }
                        else -> h.postDelayed({ ascolta() }, OGNI_MS)
                    }
                }
                ascolta()
            }
            else -> { Azioni.programma(ctx); Aggiornamenti.programma(ctx) }
        }
    }
}
