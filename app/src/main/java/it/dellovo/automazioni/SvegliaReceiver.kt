package it.dellovo.automazioni

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/** Quando suona la sveglia: suoneria al massimo. Negli altri casi riprogramma sulla prossima sveglia. */
class SvegliaReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
                when (intent.action) {
            Azioni.SCATTA -> Azioni.alControllo(ctx)
            Azioni.RICONTROLLA -> Azioni.alControllo(ctx, ricontrollo = true)
            else -> Azioni.programma(ctx)
        }
    }
}
