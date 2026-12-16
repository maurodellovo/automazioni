package it.dellovo.automazioni

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Handler
import android.os.Looper

/**
 * All'orario della prossima sveglia controlla se la sveglia sta davvero suonando.
 * Il primo controllo ascolta per qualche secondo (la sveglia può partire con un attimo di ritardo).
 */
class SvegliaReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        when (intent.action) {
            Azioni.SCATTA -> {
                val fine = goAsync()
                val h = Handler(Looper.getMainLooper())
                fun prova(n: Int) {
                    if (Azioni.svegliaSuona(ctx) || n >= 4) { Azioni.alControllo(ctx); fine.finish() }
                    else h.postDelayed({ prova(n + 1) }, 2000)
                }
                prova(0)
            }
            Azioni.RICONTROLLA -> Azioni.alControllo(ctx, intent.getIntExtra("tentativo", 8))
            else -> Azioni.programma(ctx)
        }
    }
}
