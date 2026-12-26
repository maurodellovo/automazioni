package it.dellovo.automazioni

import android.app.Notification
import android.app.Service
import android.content.Context
import android.content.Intent
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.media.AudioManager
import android.net.Uri
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.util.Log

/**
 * Luoghi (Casa, Lavoro): quando il telefono si scollega dal Bluetooth dell'auto, Automazioni accende
 * per poco la Posizione, capisce dove sei e, se sei in uno dei luoghi, fa le azioni scelte per quel luogo.
 * I luoghi e le posizioni restano solo sul telefono.
 */
object Luoghi {
    private const val TAG = "Luoghi"
    val ELENCO = listOf("casa" to "🏠 Casa", "lavoro" to "💼 Lavoro")
    class Luogo(ctx: Context, val id: String) {
        private val p = ctx.getSharedPreferences("luoghi", Context.MODE_PRIVATE)
        private fun k(n: String) = "${id}_$n"
        var attivo: Boolean get() = p.getBoolean(k("attivo"), true); set(v) = p.edit().putBoolean(k("attivo"), v).apply()
        var lat: Double get() = p.getString(k("lat"), "")?.toDoubleOrNull() ?: Double.NaN; set(v) = p.edit().putString(k("lat"), v.toString()).apply()
        var lon: Double get() = p.getString(k("lon"), "")?.toDoubleOrNull() ?: Double.NaN; set(v) = p.edit().putString(k("lon"), v.toString()).apply()
        val impostato get() = !lat.isNaN() && !lon.isNaN()
        var raggio: Int get() = p.getInt(k("raggio"), 150); set(v) = p.edit().putInt(k("raggio"), v).apply()
        /** Vecchia scelta unica (0 non toccare, 1 normale, 2 vibrazione, 3 silenzioso, 4 notifiche mute + chiamate vibrazione). */
        private val vecchia get() = p.getInt(k("suoneria"), 0)
        var cambiaSuoni: Boolean get() = p.getBoolean(k("cambiaSuoni"), vecchia != 0); set(v) = p.edit().putBoolean(k("cambiaSuoni"), v).apply()
        var chiamate: Int get() = p.getInt(k("chiamate"), when (vecchia) { 2 -> 1; 3 -> 2; 4 -> 1; else -> 0 }); set(v) = p.edit().putInt(k("chiamate"), v).apply()
        var notifiche: Int get() = p.getInt(k("notifiche"), when (vecchia) { 2 -> 1; 3 -> 2; 4 -> 2; else -> 0 }); set(v) = p.edit().putInt(k("notifiche"), v).apply()
        var posOff: Boolean get() = p.getBoolean(k("posOff"), false); set(v) = p.edit().putBoolean(k("posOff"), v).apply()
        var cancello: Boolean get() = p.getBoolean(k("cancello"), false); set(v) = p.edit().putBoolean(k("cancello"), v).apply()
        /** Il cancello si attiva solo entro questa distanza (più stretta di quella dei suoni). */
        /** Attiva il cancello anche quando, collegato all'auto, esci dal raggio. */
        var cancelloPartenza: Boolean get() = p.getBoolean(k("cancelloPartenza"), false); set(v) = p.edit().putBoolean(k("cancelloPartenza"), v).apply()
        var raggioCancello: Int get() = p.getInt(k("raggioCancello"), 80); set(v) = p.edit().putInt(k("raggioCancello"), v).apply()
        var btOff: Boolean get() = p.getBoolean(k("btOff"), false); set(v) = p.edit().putBoolean(k("btOff"), v).apply()
        var notte: Boolean get() = p.getBoolean(k("notte"), false); set(v) = p.edit().putBoolean(k("notte"), v).apply()
        var wa: Boolean get() = p.getBoolean(k("wa"), false); set(v) = p.edit().putBoolean(k("wa"), v).apply()
        var waNumero: String get() = p.getString(k("waNumero"), "") ?: ""; set(v) = p.edit().putString(k("waNumero"), v).apply()
        var waNome: String get() = p.getString(k("waNome"), "") ?: ""; set(v) = p.edit().putString(k("waNome"), v).apply()
        var waTesto: String get() = p.getString(k("waTesto"), "Sono arrivato") ?: ""; set(v) = p.edit().putString(k("waTesto"), v).apply()
    }

    fun luogo(ctx: Context, id: String) = Luogo(ctx, id)
    /** Precisione minima (metri) della posizione per attivare il cancello. */
    const val PRECISIONE_CANCELLO = 50f

    /** Ultimo esito ("gio 17/12 18:02 · Casa (40 m)"). */
    fun ultimo(ctx: Context) = ctx.getSharedPreferences("luoghi", Context.MODE_PRIVATE).getString("ultimo", "") ?: ""
    fun scriviUltimo(ctx: Context, s: String) = ctx.getSharedPreferences("luoghi", Context.MODE_PRIVATE).edit().putString("ultimo", s).apply()

    fun haPosizione(ctx: Context) =
        ctx.checkSelfPermission(android.Manifest.permission.ACCESS_FINE_LOCATION) == android.content.pm.PackageManager.PERMISSION_GRANTED
    fun haPosizioneSempre(ctx: Context) = haPosizione(ctx) && (android.os.Build.VERSION.SDK_INT < 29 ||
        ctx.checkSelfPermission(android.Manifest.permission.ACCESS_BACKGROUND_LOCATION) == android.content.pm.PackageManager.PERMISSION_GRANTED)

    /**
     * Cerca la posizione (accendendo la Posizione se serve e rispegnendola dopo) e chiama fatto(posizione o null).
     * Prende il primo punto abbastanza preciso; dopo [maxMs] usa il migliore trovato.
     */
    fun cercaPosizione(ctx: Context, maxMs: Long = 90_000L, fatto: (Location?) -> Unit) {
        if (!haPosizione(ctx)) { fatto(null); return }
        val eraSpenta = !Azioni.posizioneAccesa(ctx)
        if (eraSpenta) Azioni.posizione(ctx, true)
        val lm = ctx.getSystemService(LocationManager::class.java)
        val h = Handler(Looper.getMainLooper())
        var migliore: Location? = null
        var finito = false
        lateinit var listener: LocationListener
        fun chiudi() {
            if (finito) return
            finito = true
            h.removeCallbacksAndMessages(null)
            try { lm.removeUpdates(listener) } catch (e: Exception) {}
            if (eraSpenta) Azioni.posizione(ctx, false)
            fatto(migliore)
        }
        listener = LocationListener { loc ->
            if (migliore == null || loc.accuracy < migliore!!.accuracy) migliore = loc
            if (loc.accuracy <= 50f) chiudi()
        }
        // la Posizione appena accesa ha bisogno di un attimo prima di dare punti
        h.postDelayed({
            try {
                for (prov in listOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER))
                    if (lm.allProviders.contains(prov)) lm.requestLocationUpdates(prov, 1000L, 0f, listener, Looper.getMainLooper())
            } catch (e: SecurityException) { Log.w(TAG, e); chiudi() }
        }, if (eraSpenta) 1500L else 0L)
        h.postDelayed({ chiudi() }, maxMs)
    }

    /** Dopo aver trovato la posizione: quale luogo (se c'è) e azioni. */
    fun arrivo(ctx: Context, loc: Location?): String {
        if (loc == null) return "posizione non trovata".also { scriviUltimo(ctx, Azioni.ora() + " · " + it) }
        var trovato: Pair<String, Float>? = null
        for ((id, _) in ELENCO) {
            val l = luogo(ctx, id)
            if (!l.attivo || !l.impostato) continue
            val d = FloatArray(1); Location.distanceBetween(loc.latitude, loc.longitude, l.lat, l.lon, d)
            if (d[0] <= l.raggio + loc.accuracy.coerceAtMost(100f) && (trovato == null || d[0] < trovato.second)) trovato = id to d[0]
        }
        if (trovato == null) return "nessun luogo vicino".also { scriviUltimo(ctx, Azioni.ora() + " · " + it) }
        val (id, dist) = trovato
        val l = luogo(ctx, id)
        val nome = ELENCO.first { it.first == id }.second
        val esiti = mutableListOf<String>()
        if (l.cambiaSuoni) esiti += Audio.applica(ctx, l.chiamate, l.notifiche, volumeMax = true)
        // la Posizione si rispegne comunque se prima era spenta; con questa opzione si spegne anche se era accesa
        if (l.posOff && Azioni.posizioneAccesa(ctx)) esiti += Azioni.posizione(ctx, false)
        if (l.cancello) esiti += when {
            // per il cancello serve una posizione precisa e vicina: se è approssimativa si cambiano solo i suoni
            PartenzaService.fermoACasa(ctx) -> "cancello no (non eri partito da qui)"
            loc.accuracy > PRECISIONE_CANCELLO -> "cancello no (posizione imprecisa, ±${loc.accuracy.toInt()} m)"
            dist > l.raggioCancello -> "cancello no (${dist.toInt()} m, oltre ${l.raggioCancello} m)"
            else -> HomeAssistant.programmaCancello(ctx, if (id == "casa") "🏠 Rientrato a casa" else "Arrivato: $nome")
        }
        PartenzaService.azzeraFermo(ctx)
        val testo = "$nome (${dist.toInt()} m)" + if (esiti.isEmpty()) "" else ": " + esiti.joinToString(" · ")
        scriviUltimo(ctx, Azioni.ora() + " · " + testo)
        Prefs(ctx).ultimo = Azioni.ora() + " · Arrivo: " + testo
        return testo
    }

    @Suppress("DEPRECATION")
    private fun spegniBluetooth(ctx: Context): String = try {
        val ad = ctx.getSystemService(android.bluetooth.BluetoothManager::class.java)?.adapter
        if (ad == null || !ad.isEnabled) "Bluetooth già spento" else if (ad.disable()) "Bluetooth spento" else "Bluetooth non spento"
    } catch (e: SecurityException) { "Bluetooth: manca il permesso" }

    fun intentWhatsApp(ctx: Context, numero: String, testo: String): Intent {
        val num = AttesaSblocco.numeroPulito(numero)
        val i = Intent(Intent.ACTION_VIEW, Uri.parse("https://api.whatsapp.com/send?" +
            (if (num.isNotEmpty()) "phone=$num&" else "") + "text=" + Uri.encode(testo))).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        for (pkg in listOf("com.whatsapp", "com.whatsapp.w4b"))
            if (Intent(i).setPackage(pkg).resolveActivity(ctx.packageManager) != null) return i.setPackage(pkg)
        return i
    }
}

/** Servizio in primo piano per il minuto della ricerca della posizione, dopo che il telefono si è staccato dall'auto. */
class ParcheggioService : Service() {
    companion object {
        fun avvia(ctx: Context) {
            try { AttesaSblocco.creaCanali(ctx); ctx.startForegroundService(Intent(ctx, ParcheggioService::class.java)) }
            catch (e: Exception) { Log.w("Luoghi", e) }
        }
    }
    private var inCorso = false
    override fun onBind(intent: Intent?): IBinder? = null
    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        startForeground(44, Notification.Builder(this, AttesaSblocco.CANALE_ATTESA)
            .setSmallIcon(android.R.drawable.ic_menu_mylocation).setContentTitle("Cerco dove sei…").setOngoing(true).build())
        if (inCorso) return START_NOT_STICKY
        inCorso = true
        val inizio = System.currentTimeMillis()
        Luoghi.cercaPosizione(this) { loc ->
            Thread {
                // l'autoradio a volte si scollega e ricollega subito (all'accensione): aspetta e ricontrolla
                val resto = Prefs(this).attesaScollegamento * 1000L - (System.currentTimeMillis() - inizio)
                if (resto > 0) try { Thread.sleep(resto) } catch (e: InterruptedException) {}
                if (getSharedPreferences("luoghi", Context.MODE_PRIVATE).getBoolean("autoCollegata", false))
                    Luoghi.scriviUltimo(this, Azioni.ora() + " · scollegato e ricollegato all'auto: nessuna azione")
                else try { Luoghi.arrivo(this, loc) } catch (e: Exception) { Log.w("Luoghi", e) }
                inCorso = false
                stopForeground(STOP_FOREGROUND_REMOVE); stopSelf()
            }.start()
        }
        return START_NOT_STICKY
    }
}
