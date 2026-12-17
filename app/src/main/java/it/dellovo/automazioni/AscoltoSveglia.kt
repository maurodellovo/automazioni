package it.dellovo.automazioni

import android.app.Notification
import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.util.Log

/**
 * Ascolto della sveglia per 1 minuto (un controllo ogni 3 secondi), come servizio in primo piano
 * con il processore tenuto sveglio. Prima l'ascolto era fatto a giri di sveglie interne, ma di notte
 * Android (Doze) ne rimanda le ripetizioni anche di parecchi minuti e la sveglia veniva persa.
 */
class AscoltoSveglia : Service() {
    companion object {
        private const val OGNI_MS = 3_000L
        private const val PER_MS = 60_000L
        private const val ID = 43

        /** Avvia l'ascolto; se il telefono non lo permette, usa il vecchio metodo a giri. */
        fun avvia(ctx: Context) {
            Prefs(ctx).ultimaSveglia = Azioni.ora() + " · ascolto iniziato (se resta così, l'ascolto è stato interrotto)"
            try {
                AttesaSblocco.creaCanali(ctx)
                ctx.startForegroundService(Intent(ctx, AscoltoSveglia::class.java))
            } catch (e: Exception) {
                Log.w("AscoltoSveglia", e)
                Azioni.proseguiAscolto(ctx, System.currentTimeMillis())
            }
        }
    }

    private val h = Handler(Looper.getMainLooper())
    private var wl: PowerManager.WakeLock? = null
    private var inizio = 0L
    private var attivo = false

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        startForeground(ID, Notification.Builder(this, AttesaSblocco.CANALE_ATTESA)
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentTitle("Controllo della sveglia")
            .setOngoing(true).build())
        if (attivo) return START_NOT_STICKY
        attivo = true
        inizio = System.currentTimeMillis()
        wl = getSystemService(PowerManager::class.java)
            .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "automazioni:ascolto").apply { acquire(PER_MS + 15_000L) }
        ascolta()
        return START_NOT_STICKY
    }

    private fun ascolta() {
        when {
            Azioni.svegliaSuona(this) -> { Azioni.svegliaSentita(this); fine() }
            System.currentTimeMillis() - inizio >= PER_MS -> { Azioni.nessunaSveglia(this); fine() }
            else -> h.postDelayed({ ascolta() }, OGNI_MS)
        }
    }

    private fun fine() {
        h.removeCallbacksAndMessages(null)
        try { wl?.let { if (it.isHeld) it.release() } } catch (e: Exception) {}
        attivo = false
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        h.removeCallbacksAndMessages(null)
        try { wl?.let { if (it.isHeld) it.release() } } catch (e: Exception) {}
        super.onDestroy()
    }
}
