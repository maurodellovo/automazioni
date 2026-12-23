package it.dellovo.automazioni

import android.app.Notification
import android.app.Service
import android.content.Context
import android.content.Intent
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.util.Log

/**
 * Al collegamento all'auto: se sei a Casa (posizione precisa, entro il raggio del cancello),
 * segue la posizione e quando esci dal raggio programma il cancello (attesa + Annulla).
 * Si ferma se ti scolleghi dall'auto, se non parti entro [MAX_MS] o se non eri a Casa.
 */
class PartenzaService : Service() {
    companion object {
        private const val TAG = "Partenza"
        private const val MAX_MS = 15 * 60_000L
        private const val VERIFICA_MS = 90_000L

        /** Il luogo (se c'è) con "cancello anche alla partenza". */
        fun luogo(ctx: Context): Luoghi.Luogo? = Luoghi.ELENCO.map { Luoghi.luogo(ctx, it.first) }
            .firstOrNull { it.attivo && it.impostato && it.cancello && it.cancelloPartenza }

        fun avvia(ctx: Context) {
            if (luogo(ctx) == null || !Luoghi.haPosizioneSempre(ctx)) return
            try { AttesaSblocco.creaCanali(ctx); ctx.startForegroundService(Intent(ctx, PartenzaService::class.java)) }
            catch (e: Exception) { Log.w(TAG, e) }
        }
        fun ferma(ctx: Context) { try { ctx.stopService(Intent(ctx, PartenzaService::class.java)) } catch (e: Exception) {} }
    }

    private val h = Handler(Looper.getMainLooper())
    private var avviato = false
    private var aCasa = false
    private var eraSpenta = false
    private var finito = false
    private var listener: LocationListener? = null

    override fun onBind(intent: Intent?): IBinder? = null

    private fun notifica(testo: String) = Notification.Builder(this, AttesaSblocco.CANALE_ATTESA)
        .setSmallIcon(android.R.drawable.ic_menu_mylocation).setContentTitle("🚪 Partenza da Casa")
        .setContentText(testo).setOngoing(true).build()

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        startForeground(45, notifica("Controllo se sei a Casa…"))
        if (avviato) return START_NOT_STICKY
        avviato = true
        val l = luogo(this) ?: run { fine(null); return START_NOT_STICKY }
        eraSpenta = !Azioni.posizioneAccesa(this)
        if (eraSpenta) Azioni.posizione(this, true)
        val lm = getSystemService(LocationManager::class.java)
        val ascolta = LocationListener { loc -> punto(l, loc) }
        listener = ascolta
        h.postDelayed({
            try {
                for (prov in listOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER))
                    if (lm.allProviders.contains(prov)) lm.requestLocationUpdates(prov, 2000L, 0f, ascolta, Looper.getMainLooper())
            } catch (e: SecurityException) { Log.w(TAG, e); fine("partenza: manca il permesso della posizione") }
        }, if (eraSpenta) 1500L else 0L)
        h.postDelayed({ if (!aCasa) fine("partenza: posizione non abbastanza precisa, cancello no") }, VERIFICA_MS)
        h.postDelayed({ fine("partenza: non sei uscito dal raggio entro 15 minuti, cancello no") }, MAX_MS)
        return START_NOT_STICKY
    }

    private fun punto(l: Luoghi.Luogo, loc: Location) {
        if (finito || loc.accuracy > Luoghi.PRECISIONE_CANCELLO) return
        val d = FloatArray(1); Location.distanceBetween(loc.latitude, loc.longitude, l.lat, l.lon, d)
        val dist = d[0]
        if (!aCasa) {
            if (dist > l.raggioCancello) { fine(null); return }   // non eri a Casa: nulla da fare
            aCasa = true
            getSystemService(android.app.NotificationManager::class.java)
                .notify(45, notifica("Sei a Casa: quando esci dal raggio (${l.raggioCancello} m) attivo il cancello"))
            return
        }
        if (dist > l.raggioCancello) {
            val esito = HomeAssistant.programmaCancello(this)
            fine("Partenza (${dist.toInt()} m): $esito")
        }
    }

    private fun fine(testo: String?) {
        if (finito) return
        finito = true
        if (testo != null) {
            Luoghi.scriviUltimo(this, Azioni.ora() + " · " + testo)
            Prefs(this).ultimo = Azioni.ora() + " · " + testo
        }
        stopForeground(STOP_FOREGROUND_REMOVE); stopSelf()
    }

    override fun onDestroy() {
        finito = true
        h.removeCallbacksAndMessages(null)
        listener?.let { try { getSystemService(LocationManager::class.java).removeUpdates(it) } catch (e: Exception) {} }
        if (eraSpenta) Azioni.posizione(this, false)
        super.onDestroy()
    }
}
