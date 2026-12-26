package it.dellovo.automazioni

import android.bluetooth.BluetoothDevice
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Handler
import android.os.Looper

/** Bluetooth dell'auto: al collegamento le azioni dell'auto, allo scollegamento la ricerca del luogo (Casa, Lavoro). */
class BluetoothReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        val prefs = Prefs(ctx)
        val dev: BluetoothDevice? = if (Build.VERSION.SDK_INT >= 33)
            intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE, BluetoothDevice::class.java)
        else @Suppress("DEPRECATION") intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE)
        val indirizzo = try { dev?.address } catch (e: SecurityException) { null } ?: return
        if (indirizzo !in prefs.dispositivi) return
        val lp = ctx.getSharedPreferences("luoghi", Context.MODE_PRIVATE)
        if (intent.action == BluetoothDevice.ACTION_ACL_DISCONNECTED) {
            // sceso dall'auto: capisce dove sei e fa le azioni del luogo
            lp.edit().putBoolean("autoCollegata", false).apply()
            PartenzaService.ferma(ctx)
            if (prefs.luoghiAttivo) ParcheggioService.avvia(ctx)
            return
        }
        if (intent.action == BluetoothDevice.ACTION_ACL_CONNECTED) {
            lp.edit().putBoolean("autoCollegata", true).apply()
            // sei di nuovo in auto: un conto alla rovescia dell'arrivo ancora in corso non vale più
            if (CancelloActivity.quando(ctx) > System.currentTimeMillis()) {
                HomeAssistant.annulla(ctx)
                Luoghi.scriviUltimo(ctx, Azioni.ora() + " · cancello annullato (di nuovo collegato all'auto)")
            }
            if (prefs.luoghiAttivo) PartenzaService.avvia(ctx)
        }
        if (!prefs.auto) return
        Azioni.azioniAuto(ctx)
        if (!prefs.autoMedia) return
        // l'autoradio a volte reimposta il volume appena si collega l'audio: si ripete dopo qualche secondo
        val fine = goAsync()
        Handler(Looper.getMainLooper()).postDelayed({
            Azioni.mediaAlMassimo(ctx, registra = false)
            Handler(Looper.getMainLooper()).postDelayed({ Azioni.mediaAlMassimo(ctx, registra = false); fine.finish() }, 4000)
        }, 3000)
    }
}
