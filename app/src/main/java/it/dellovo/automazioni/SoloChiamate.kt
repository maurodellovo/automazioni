package it.dellovo.automazioni

import android.app.NotificationManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.util.Log
import android.widget.RemoteViews
import android.widget.Toast

/**
 * Modalità "Notte": spegne il Bluetooth (e lo riaccende alla fine, se era acceso) e attiva
 * Non disturbare con una regola che lascia squillare le chiamate di chiunque
 * (e le chiamate ripetute), lascia passare sveglie e audio multimediale, e zittisce le notifiche.
 * Le regole di Non disturbare che c'erano prima vengono salvate e rimesse alla disattivazione.
 * Finisce quando si tocca il widget (e allora partono le azioni del mattino), quando ti colleghi all'auto,
 * o se Non disturbare viene spento in altro modo (per esempio dal Centro di controllo).
 */
object SoloChiamate {
    private const val TAG = "SoloChiamate"
    private const val P = "solochiamate"

    private fun sp(ctx: Context) = ctx.getSharedPreferences(P, Context.MODE_PRIVATE)
    fun attiva(ctx: Context) = sp(ctx).getBoolean("attiva", false)
    /** Vero se questa Notte ha attivato Non disturbare (opzione "notifiche mute"). */
    fun usaNonDisturbare(ctx: Context) = sp(ctx).getBoolean("dnd", true)

    /** Attiva o disattiva; restituisce il messaggio da mostrare. */
    fun cambia(ctx: Context): String = if (attiva(ctx)) {
        val r = disattiva(ctx)
        val m = Azioni.fineNotte(ctx)
        if (m.isEmpty()) r else "$r · $m"
    } else if (!Prefs(ctx).notteAbilitata) "Notte è disattivata: riattivala nell'app Automazioni" else accendi(ctx)

    fun accendi(ctx: Context): String {
        val prefs = Prefs(ctx)
        val nm = ctx.getSystemService(NotificationManager::class.java)
        if (prefs.notteMute && !nm.isNotificationPolicyAccessGranted) return "Serve l'accesso a \"Non disturbare\": aprilo dall'app Automazioni"
        val esiti = mutableListOf<String>()
        sp(ctx).edit().putBoolean("attiva", true).putBoolean("dnd", false).putBoolean("btSpento", false).commit()
        if (prefs.notteMute) try {
            val vecchia = nm.notificationPolicy
            sp(ctx).edit()
                .putBoolean("dnd", true)
                .putInt("cat", vecchia.priorityCategories)
                .putInt("chiamate", vecchia.priorityCallSenders)
                .putInt("messaggi", vecchia.priorityMessageSenders)
                .putInt("effetti", vecchia.suppressedVisualEffects)
                .putInt("filtro", nm.currentInterruptionFilter)
                .commit()
            var cat = NotificationManager.Policy.PRIORITY_CATEGORY_CALLS or
                NotificationManager.Policy.PRIORITY_CATEGORY_REPEAT_CALLERS
            if (Build.VERSION.SDK_INT >= 28) cat = cat or
                NotificationManager.Policy.PRIORITY_CATEGORY_ALARMS or
                NotificationManager.Policy.PRIORITY_CATEGORY_MEDIA
            // effetti visivi = 0: le notifiche continuano a comparire, solo senza suono
            nm.notificationPolicy = NotificationManager.Policy(cat,
                NotificationManager.Policy.PRIORITY_SENDERS_ANY, NotificationManager.Policy.PRIORITY_SENDERS_ANY, 0)
            nm.setInterruptionFilter(NotificationManager.INTERRUPTION_FILTER_PRIORITY)
            esiti += "notifiche mute, le chiamate squillano"
        } catch (e: Exception) {
            Log.w(TAG, e); sp(ctx).edit().putBoolean("dnd", false).apply(); esiti += "notifiche: non è stato possibile silenziarle"
        }
        if (prefs.notteBluetooth) esiti += spegniBluetooth(ctx)
        // la Posizione si spegne e nessuna automazione la riaccende
        if (prefs.nottePosizione) esiti += Azioni.posizione(ctx, false)
        if (esiti.isEmpty()) esiti += "nessuna opzione attiva"
        aggiornaWidget(ctx)
        return ("🌙 Notte: " + esiti.joinToString(" · ")).also { prefs.ultimo = Azioni.ora() + " · " + it }
    }

    /** Rimette le regole di prima. Con spegniNonDisturbare = true toglie anche Non disturbare. */
    fun disattiva(ctx: Context, spegniNonDisturbare: Boolean = true): String {
        val s = sp(ctx)
        if (!s.getBoolean("attiva", false)) { aggiornaWidget(ctx); return "Notte non era attiva" }
        val nm = ctx.getSystemService(NotificationManager::class.java)
        s.edit().putBoolean("attiva", false).commit()
        if (s.getBoolean("dnd", true)) try {
            if (nm.isNotificationPolicyAccessGranted) {
                nm.notificationPolicy = NotificationManager.Policy(s.getInt("cat", 0), s.getInt("chiamate", 0),
                    s.getInt("messaggi", 0), s.getInt("effetti", 0))
                if (spegniNonDisturbare) {
                    val prima = s.getInt("filtro", NotificationManager.INTERRUPTION_FILTER_ALL)
                    nm.setInterruptionFilter(if (prima == NotificationManager.INTERRUPTION_FILTER_UNKNOWN) NotificationManager.INTERRUPTION_FILTER_ALL else prima)
                }
            }
        } catch (e: Exception) { Log.w(TAG, e) }
        val bt = if (s.getBoolean("btSpento", false)) { s.edit().putBoolean("btSpento", false).apply(); " · " + Azioni.accendiBluetooth(ctx) } else ""
        aggiornaWidget(ctx)
        return "🔔 Normale: suoni e notifiche come prima$bt".also { Prefs(ctx).ultimo = Azioni.ora() + " · " + it }
    }

    /** Spegne il Bluetooth se è acceso e si ricorda di riaccenderlo alla fine di "Notte". */
    @Suppress("DEPRECATION")
    private fun spegniBluetooth(ctx: Context): String {
        val ad = ctx.getSystemService(android.bluetooth.BluetoothManager::class.java)?.adapter ?: return "Bluetooth non presente"
        return try {
            if (!ad.isEnabled) { sp(ctx).edit().putBoolean("btSpento", false).apply(); "Bluetooth già spento" }
            else if (ad.disable()) { sp(ctx).edit().putBoolean("btSpento", true).apply(); "Bluetooth spento" }
            else "il telefono non ha permesso di spegnere il Bluetooth"
        } catch (e: SecurityException) {
            Log.w(TAG, e); "Bluetooth: manca il permesso \"Dispositivi nelle vicinanze\""
        }
    }

    fun aggiornaWidget(ctx: Context) {
        val am = AppWidgetManager.getInstance(ctx)
        val ids = am.getAppWidgetIds(ComponentName(ctx, SoloChiamateWidget::class.java))
        if (ids.isNotEmpty()) SoloChiamateWidget.disegna(ctx, am, ids)
    }
}

/** Widget 1×1: un tocco attiva o disattiva "Notte". */
class SoloChiamateWidget : AppWidgetProvider() {
    companion object {
        const val TOCCO = "it.dellovo.automazioni.SOLO_CHIAMATE"
        fun disegna(ctx: Context, am: AppWidgetManager, ids: IntArray) {
            val on = SoloChiamate.attiva(ctx)
            val v = RemoteViews(ctx.packageName, R.layout.widget_solo_chiamate)
            v.setTextViewText(R.id.icona, if (on) "🌙" else "🔔")
            v.setTextViewText(R.id.etichetta, if (on) "Notte" else "Normale")
            v.setInt(R.id.sfondo, "setBackgroundResource", if (on) R.drawable.widget_on else R.drawable.widget_off)
            val pi = PendingIntent.getBroadcast(ctx, 7,
                Intent(ctx, SoloChiamateWidget::class.java).setAction(TOCCO),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
            v.setOnClickPendingIntent(R.id.sfondo, pi)
            am.updateAppWidget(ids, v)
        }
    }

    override fun onUpdate(ctx: Context, am: AppWidgetManager, ids: IntArray) = disegna(ctx, am, ids)

    override fun onReceive(ctx: Context, intent: Intent) {
        if (intent.action == TOCCO) {
            if (!Azioni.haNonDisturbare(ctx)) {
                Toast.makeText(ctx, "Serve l'accesso a \"Non disturbare\": dallo nell'app Automazioni", Toast.LENGTH_LONG).show()
                return
            }
            Toast.makeText(ctx, SoloChiamate.cambia(ctx), Toast.LENGTH_SHORT).show()
            return
        }
        super.onReceive(ctx, intent)
    }
}

/** Se Non disturbare viene spento in altro modo, chiude "Notte" e rimette le regole di prima. */
class FiltroReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        if (!SoloChiamate.attiva(ctx) || !SoloChiamate.usaNonDisturbare(ctx)) return
        val nm = ctx.getSystemService(NotificationManager::class.java)
        if (nm.currentInterruptionFilter == NotificationManager.INTERRUPTION_FILTER_ALL)
            SoloChiamate.disattiva(ctx, spegniNonDisturbare = false)
    }
}
