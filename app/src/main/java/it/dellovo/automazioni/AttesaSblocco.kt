package it.dellovo.automazioni

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.Uri
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.provider.Settings

/**
 * Dopo la sveglia resta in attesa (con una piccola notifica silenziosa, obbligatoria per Android)
 * e al primo sblocco del telefono apre WhatsApp con il messaggio già scritto.
 */
class AttesaSblocco : Service() {

    companion object {
        const val CANALE_ATTESA = "attesa"
        const val CANALE_MSG = "messaggio"
        private const val ID_ATTESA = 10
        private const val ID_MSG = 11
        private const val DURATA_MS = 2 * 60 * 60_000L // dopo 2 ore senza sblocco si annulla

        fun creaCanali(ctx: Context) {
            val nm = ctx.getSystemService(NotificationManager::class.java)
            nm.createNotificationChannel(NotificationChannel(CANALE_ATTESA, "In attesa dello sblocco", NotificationManager.IMPORTANCE_MIN))
            nm.createNotificationChannel(NotificationChannel(CANALE_MSG, "Messaggio WhatsApp", NotificationManager.IMPORTANCE_HIGH))
        }

        fun avvia(ctx: Context) {
            creaCanali(ctx)
            ctx.startForegroundService(Intent(ctx, AttesaSblocco::class.java))
        }

        /** Intent che apre la chat WhatsApp con il testo già scritto. */
        fun intentWhatsApp(ctx: Context): Intent {
            val p = Prefs(ctx)
            val num = numeroPulito(p.waNumero)
            val uri = Uri.parse("https://api.whatsapp.com/send?" +
                (if (num.isNotEmpty()) "phone=$num&" else "") + "text=" + Uri.encode(p.waTesto))
            val i = Intent(Intent.ACTION_VIEW, uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            val pm = ctx.packageManager
            for (pkg in listOf("com.whatsapp", "com.whatsapp.w4b")) {
                if (Intent(i).setPackage(pkg).resolveActivity(pm) != null) return i.setPackage(pkg)
            }
            return i
        }

        fun numeroPulito(n: String): String {
            var s = n.filter { it.isDigit() || it == '+' }.removePrefix("+")
            if (s.startsWith("00")) s = s.substring(2)
            if (s.length == 10 && s.startsWith("3")) s = "39$s" // cellulare italiano senza prefisso
            return s
        }

        /** Apre WhatsApp; se Android non lo permette, mostra una notifica da toccare. */
        fun apriOppureNotifica(ctx: Context) {
            val aperto = Settings.canDrawOverlays(ctx) && try { ctx.startActivity(intentWhatsApp(ctx)); true } catch (e: Exception) { false }
            if (!aperto) notificaMessaggio(ctx)
            Prefs(ctx).ultimo = Azioni.ora() + " · WhatsApp " + (if (aperto) "aperto allo sblocco" else "in notifica da toccare")
        }

        fun notificaMessaggio(ctx: Context) {
            creaCanali(ctx)
            val pi = PendingIntent.getActivity(ctx, 5, intentWhatsApp(ctx), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
            val n = Notification.Builder(ctx, CANALE_MSG)
                .setSmallIcon(android.R.drawable.stat_notify_chat)
                .setContentTitle("✉️ Messaggio pronto")
                .setContentText(Prefs(ctx).waTesto)
                .setContentIntent(pi).setAutoCancel(true).build()
            ctx.getSystemService(NotificationManager::class.java).notify(ID_MSG, n)
        }
    }

    private val mano = Handler(Looper.getMainLooper())
    private var registrato = false

    private val sblocco = object : BroadcastReceiver() {
        override fun onReceive(c: Context, i: Intent) {
            // un attimo di pausa: lascia chiudere la schermata di blocco
            mano.postDelayed({ apriOppureNotifica(this@AttesaSblocco); stopSelf() }, 800)
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val n = Notification.Builder(this, CANALE_ATTESA)
            .setSmallIcon(android.R.drawable.stat_notify_chat)
            .setContentTitle("Messaggio WhatsApp al prossimo sblocco")
            .setOngoing(true).build()
        startForeground(ID_ATTESA, n)
        if (!registrato) { registerReceiver(sblocco, IntentFilter(Intent.ACTION_USER_PRESENT)); registrato = true }
        mano.removeCallbacksAndMessages(null)
        mano.postDelayed({ stopSelf() }, DURATA_MS)
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        if (registrato) try { unregisterReceiver(sblocco) } catch (_: Exception) {}
        mano.removeCallbacksAndMessages(null)
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null
}
