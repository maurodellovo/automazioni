package it.dellovo.automazioni

import android.bluetooth.BluetoothDevice
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Handler
import android.os.Looper

/** Quando si collega il Bluetooth dell'auto: volume media al massimo. */
class BluetoothReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        val prefs = Prefs(ctx)
        if (!prefs.auto) return
        val dev: BluetoothDevice? = if (Build.VERSION.SDK_INT >= 33)
            intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE, BluetoothDevice::class.java)
        else @Suppress("DEPRECATION") intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE)
        val indirizzo = try { dev?.address } catch (e: SecurityException) { null } ?: return
        if (indirizzo !in prefs.dispositivi) return
        Azioni.mediaAlMassimo(ctx)
        // l'autoradio a volte reimposta il volume appena si collega l'audio: si ripete dopo qualche secondo
        val fine = goAsync()
        Handler(Looper.getMainLooper()).postDelayed({
            Azioni.mediaAlMassimo(ctx)
            Handler(Looper.getMainLooper()).postDelayed({ Azioni.mediaAlMassimo(ctx); fine.finish() }, 4000)
        }, 3000)
    }
}
