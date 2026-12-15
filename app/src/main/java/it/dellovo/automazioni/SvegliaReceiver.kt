package it.dellovo.automazioni

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/** Quando suona la sveglia: suoneria al massimo. Negli altri casi riprogramma sulla prossima sveglia. */
class SvegliaReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        if (intent.action == Azioni.SCATTA && Prefs(ctx).sveglia) Azioni.suoneriaAlMassimo(ctx)
        Azioni.programma(ctx)
    }
}
