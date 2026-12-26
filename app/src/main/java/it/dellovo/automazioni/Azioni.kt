package it.dellovo.automazioni

import android.app.AlarmManager
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.os.Build
import android.util.Log

/** Impostazioni salvate. */
class Prefs(ctx: Context) {
    private val p = ctx.getSharedPreferences("automazioni", Context.MODE_PRIVATE)
    var sveglia: Boolean
        get() = p.getBoolean("sveglia", true)
        set(v) = p.edit().putBoolean("sveglia", v).apply()
    var svSuoneria: Boolean
        get() = p.getBoolean("svSuoneria", true)
        set(v) = p.edit().putBoolean("svSuoneria", v).apply()
    var svVibrazione: Boolean
        get() = p.getBoolean("svVibrazione", true)
        set(v) = p.edit().putBoolean("svVibrazione", v).apply()
    var svBluetooth: Boolean
        get() = p.getBoolean("svBluetooth", true)
        set(v) = p.edit().putBoolean("svBluetooth", v).apply()
    var waAttivo: Boolean
        get() = p.getBoolean("waAttivo", false)
        set(v) = p.edit().putBoolean("waAttivo", v).apply()
    var waNome: String
        get() = p.getString("waNome", "") ?: ""
        set(v) = p.edit().putString("waNome", v).apply()
    /** Il messaggio si prepara solo se la sveglia suona prima di quest'ora (sveglia del mattino). */
    var waEntroOra: Int
        get() = p.getInt("waEntroOra", 10)
        set(v) = p.edit().putInt("waEntroOra", v).apply()
    var waNumero: String
        get() = p.getString("waNumero", "") ?: ""
        set(v) = p.edit().putString("waNumero", v).apply()
    var waTesto: String
        get() = p.getString("waTesto", "Buongiorno 😘") ?: ""
        set(v) = p.edit().putString("waTesto", v).apply()
    /** Giorni della settimana (Calendar.DAY_OF_WEEK: 1 = domenica … 7 = sabato). */
    var waGiorni: Set<String>
        get() = p.getStringSet("waGiorni", (1..7).map { it.toString() }.toSet()) ?: emptySet()
        set(v) = p.edit().putStringSet("waGiorni", v).apply()
    var auto: Boolean
        get() = p.getBoolean("auto", true)
        set(v) = p.edit().putBoolean("auto", v).apply()
    /** Aggiornamenti GitHub delle app calcio e film. */
    var aggAttivo: Boolean
        get() = p.getBoolean("aggAttivo", true)
        set(v) = p.edit().putBoolean("aggAttivo", v).apply()
    var ghToken: String
        get() = p.getString("ghToken", "") ?: ""
        set(v) = p.edit().putString("ghToken", v).apply()
    // Home Assistant (cancello): restano solo sul telefono
    var haUrl: String
        get() = p.getString("haUrl", "") ?: ""
        set(v) = p.edit().putString("haUrl", v).apply()
    var haToken: String
        get() = p.getString("haToken", "") ?: ""
        set(v) = p.edit().putString("haToken", v).apply()
    var haEntita: String
        get() = p.getString("haEntita", "switch.cancello") ?: ""
        set(v) = p.edit().putString("haEntita", v).apply()
    /** Secondi di attesa (con pulsante Annulla) prima di attivare il cancello; 0 = subito. */
    var haAttesa: Int
        get() = p.getInt("haAttesa", 30)
        set(v) = p.edit().putInt("haAttesa", v).apply()
    /** Secondi da aspettare dopo lo scollegamento dall'auto prima di considerarlo un arrivo. */
    var attesaScollegamento: Int
        get() = p.getInt("attesaScollegamento", 12)
        set(v) = p.edit().putInt("attesaScollegamento", v).apply()
    /** Entità da spegnere prima del comando del cancello (vuoto = niente). */
    var haPrima: String
        get() = p.getString("haPrima", "input_boolean.arresta") ?: ""
        set(v) = p.edit().putString("haPrima", v).apply()
    var aggProssimo: Long
        get() = p.getLong("aggProssimo", 0)
        set(v) = p.edit().putLong("aggProssimo", v).apply()
    var aggProssimeApp: String
        get() = p.getString("aggProssimeApp", "") ?: ""
        set(v) = p.edit().putString("aggProssimeApp", v).apply()
    fun leggi(chiave: String, base: String) = p.getString(chiave, base) ?: base
    fun scrivi(chiave: String, v: String) = p.edit().putString(chiave, v).apply()
    var aggUltimo: String
        get() = p.getString("aggUltimo", "") ?: ""
        set(v) = p.edit().putString("aggUltimo", v).apply()
    /** Indirizzo di casa per il widget "Casa". */
    var casa: String
        get() = p.getString("casa", "") ?: ""
        set(v) = p.edit().putString("casa", v).apply()
    /** Luoghi: allo scollegamento dall'auto capisce se sei a Casa o al Lavoro. */
    var luoghiAttivo: Boolean
        get() = p.getBoolean("luoghiAttivo", false)
        set(v) = p.edit().putBoolean("luoghiAttivo", v).apply()
    /** Opzioni di Notte. */
    var notteAbilitata: Boolean
        get() = p.getBoolean("notteAbilitata", true)
        set(v) = p.edit().putBoolean("notteAbilitata", v).apply()
    var notteMute: Boolean
        get() = p.getBoolean("notteMute", true)
        set(v) = p.edit().putBoolean("notteMute", v).apply()
    var notteChiamate: Int
        get() = p.getInt("notteChiamate", 0)
        set(v) = p.edit().putInt("notteChiamate", v).apply()
    var notteNotifiche: Int
        get() = p.getInt("notteNotifiche", 2)
        set(v) = p.edit().putInt("notteNotifiche", v).apply()
    var notteBluetooth: Boolean
        get() = p.getBoolean("notteBluetooth", true)
        set(v) = p.edit().putBoolean("notteBluetooth", v).apply()
    var nottePosizione: Boolean
        get() = p.getBoolean("nottePosizione", true)
        set(v) = p.edit().putBoolean("nottePosizione", v).apply()
    var autoMedia: Boolean
        get() = p.getBoolean("autoMedia", true)
        set(v) = p.edit().putBoolean("autoMedia", v).apply()
    var autoSuoneria: Boolean
        get() = p.getBoolean("autoSuoneria", true)
        set(v) = p.edit().putBoolean("autoSuoneria", v).apply()
    var autoVibrazione: Boolean
        get() = p.getBoolean("autoVibrazione", true)
        set(v) = p.edit().putBoolean("autoVibrazione", v).apply()
    /** Indirizzi Bluetooth dei dispositivi "auto". */
    var dispositivi: Set<String>
        get() = p.getStringSet("dispositivi", emptySet()) ?: emptySet()
        set(v) = p.edit().putStringSet("dispositivi", v).apply()
    /** Orario (ms) per cui è programmato l'intervento sulla sveglia. */
    var programmato: Long
        get() = p.getLong("programmato", 0)
        set(v) = p.edit().putLong("programmato", v).apply()
    var ultimoScatto: Long
        get() = p.getLong("ultimoScatto", 0)
        set(v) = p.edit().putLong("ultimoScatto", v).apply()
    var ultimaSveglia: String
        get() = p.getString("ultimaSveglia", "") ?: ""
        set(v) = p.edit().putString("ultimaSveglia", v).apply()
    var ultimo: String
        get() = p.getString("ultimo", "") ?: ""
        set(v) = p.edit().putString("ultimo", v).apply()
}

object Azioni {
    const val SCATTA = "it.dellovo.automazioni.SCATTA"
    const val RICONTROLLA = "it.dellovo.automazioni.RICONTROLLA"
    private const val TAG = "Automazioni"

    fun haNonDisturbare(ctx: Context) =
        ctx.getSystemService(NotificationManager::class.java).isNotificationPolicyAccessGranted

    fun puoSveglieEsatte(ctx: Context) =
        Build.VERSION.SDK_INT < 31 || ctx.getSystemService(AlarmManager::class.java).canScheduleExactAlarms()

    /** Alla sveglia: in base alle opzioni, suoneria al massimo e/o vibrazione insieme alla suoneria. */
    fun suoneriaAlMassimo(ctx: Context): String {
        val prefs = Prefs(ctx)
        val esiti = mutableListOf<String>()
        if (prefs.svSuoneria) esiti += soloSuoneria(ctx)
        if (prefs.svVibrazione) esiti += vibrazioneSuoneria(ctx)
        if (prefs.svBluetooth) esiti += accendiBluetooth(ctx)
        if (esiti.isEmpty()) esiti += "Nessuna opzione attiva"
        return esiti.joinToString(" · ").also { prefs.ultimo = ora() + " · " + it }
    }

    /**
     * Non disturbare che lascia passare le chiamate di chiunque (anche quelle delle app come WhatsApp,
     * che Android tratta come chiamate) e blocca le notifiche; suoneria in sola vibrazione.
     * Si toglie con la suoneria al massimo (collegamento all'auto, risveglio, luogo con "suoneria normale").
     */
    fun notificheMuteChiamateVibrano(ctx: Context): String = Audio.applica(ctx, 1, 2)

    /** Toglie silenzioso e "Non disturbare" e porta la suoneria al massimo. */
    fun soloSuoneria(ctx: Context): String {
        val am = ctx.getSystemService(AudioManager::class.java)
        val nm = ctx.getSystemService(NotificationManager::class.java)
        return try {
            if (haNonDisturbare(ctx)) {
                // toglie "Non disturbare", altrimenti la suoneria resterebbe muta
                nm.setInterruptionFilter(NotificationManager.INTERRUPTION_FILTER_ALL)
            }
            am.ringerMode = AudioManager.RINGER_MODE_NORMAL
            am.setStreamVolume(AudioManager.STREAM_RING, am.getStreamMaxVolume(AudioManager.STREAM_RING), 0)
            "Suoneria al massimo (${am.getStreamVolume(AudioManager.STREAM_RING)}/${am.getStreamMaxVolume(AudioManager.STREAM_RING)})"
        } catch (e: SecurityException) {
            Log.w(TAG, e)
            "Serve l'accesso a \"Non disturbare\" per togliere il silenzioso"
        }
    }

    /** Collegamento all'auto: in base alle opzioni, volume media al massimo, suoneria al massimo e vibrazione. */
    fun azioniAuto(ctx: Context): String {
        val prefs = Prefs(ctx)
        val esiti = mutableListOf<String>()
        // il collegamento all'auto chiude la modalità "Notte" e rimette tutto come prima
        if (SoloChiamate.attiva(ctx)) { SoloChiamate.disattiva(ctx); esiti += "Notte disattivata" }
        if (prefs.autoMedia) esiti += mediaAlMassimo(ctx, registra = false)
        if (prefs.autoSuoneria) esiti += soloSuoneria(ctx)
        if (prefs.autoVibrazione) esiti += vibrazioneSuoneria(ctx)
        if (esiti.isEmpty()) esiti += "Nessuna opzione attiva"
        return esiti.joinToString(" · ").also { prefs.ultimo = ora() + " · Auto: " + it }
    }

    /** Permesso "impostazioni protette" (dato una volta con pm grant): serve per accendere/spegnere la Posizione. */
    fun haImpostazioniProtette(ctx: Context) =
        ctx.checkSelfPermission(android.Manifest.permission.WRITE_SECURE_SETTINGS) == android.content.pm.PackageManager.PERMISSION_GRANTED

    fun posizioneAccesa(ctx: Context) =
        ctx.getSystemService(android.location.LocationManager::class.java).isLocationEnabled

    /** Accende o spegne la Posizione (GPS). Restituisce il messaggio da mostrare. */
    fun posizione(ctx: Context, accesa: Boolean): String {
        if (!haImpostazioniProtette(ctx)) return "Posizione: manca il permesso \"impostazioni protette\""
        if (posizioneAccesa(ctx) == accesa) return if (accesa) "Posizione già accesa" else "Posizione già spenta"
        try {
            // Android 10+: metodo di sistema, permesso con WRITE_SECURE_SETTINGS
            val lm = ctx.getSystemService(android.location.LocationManager::class.java)
            lm.javaClass.getMethod("setLocationEnabledForUser", Boolean::class.javaPrimitiveType, android.os.UserHandle::class.java)
                .invoke(lm, accesa, android.os.Process.myUserHandle())
        } catch (e: Exception) {
            Log.w(TAG, e)
            try {
                @Suppress("DEPRECATION")
                android.provider.Settings.Secure.putInt(ctx.contentResolver, android.provider.Settings.Secure.LOCATION_MODE,
                    if (accesa) android.provider.Settings.Secure.LOCATION_MODE_HIGH_ACCURACY else android.provider.Settings.Secure.LOCATION_MODE_OFF)
            } catch (e2: Exception) { Log.w(TAG, e2) }
        }
        return when {
            posizioneAccesa(ctx) == accesa -> if (accesa) "Posizione accesa" else "Posizione spenta"
            else -> "il telefono non ha permesso di ${if (accesa) "accendere" else "spegnere"} la Posizione"
        }
    }

    fun puoScrivereImpostazioni(ctx: Context) = android.provider.Settings.System.canWrite(ctx)

    /** Attiva "Vibra quando squilla" (suoneria e vibrazione insieme). Su alcuni telefoni Android non lo permette. */
    fun vibrazioneSuoneria(ctx: Context): String {
        if (!puoScrivereImpostazioni(ctx)) return "vibrazione: manca il permesso \"Modifica impostazioni di sistema\""
        return try {
            android.provider.Settings.System.putInt(ctx.contentResolver, android.provider.Settings.System.VIBRATE_WHEN_RINGING, 1)
            if (android.provider.Settings.System.getInt(ctx.contentResolver, android.provider.Settings.System.VIBRATE_WHEN_RINGING, 0) == 1)
                "vibrazione attiva" else "vibrazione: il telefono non ha accettato la modifica"
        } catch (e: Exception) {
            Log.w(TAG, e); "vibrazione: questo telefono non permette di cambiarla da un'app"
        }
    }

    /** Accende il Bluetooth (possibile perché l'app dichiara targetSdk 32: dal 33 Android lo vieta alle app). */
    @Suppress("DEPRECATION")
    fun accendiBluetooth(ctx: Context): String {
        val ad = ctx.getSystemService(android.bluetooth.BluetoothManager::class.java)?.adapter ?: return "Bluetooth non presente"
        return try {
            if (ad.isEnabled) "Bluetooth già acceso"
            else if (ad.enable()) "Bluetooth acceso" else "il telefono non ha permesso di accendere il Bluetooth"
        } catch (e: SecurityException) {
            Log.w(TAG, e); "Bluetooth: manca il permesso \"Dispositivi nelle vicinanze\""
        }
    }

    /** Volume dei media al massimo. */
    fun mediaAlMassimo(ctx: Context, registra: Boolean = true): String {
        val am = ctx.getSystemService(AudioManager::class.java)
        am.setStreamVolume(AudioManager.STREAM_MUSIC, am.getStreamMaxVolume(AudioManager.STREAM_MUSIC), 0)
        return "Volume media al massimo (${am.getStreamVolume(AudioManager.STREAM_MUSIC)}/${am.getStreamMaxVolume(AudioManager.STREAM_MUSIC)})"
            .also { if (registra) Prefs(ctx).ultimo = ora() + " · " + it }
    }

    /**
     * Programma un controllo all'orario della "prossima sveglia" che Android conosce.
     * L'Orologio di Xiaomi, se la sveglia è a più di un'ora, comunica l'orario dell'avviso
     * "sveglia imminente" (un'ora prima): al controllo si verifica se è così e si rimanda.
     */
    fun programma(ctx: Context) {
        // l'ascolto della sveglia non c'è più: le azioni del mattino partono quando si disattiva Notte.
        // Qui si cancella soltanto un eventuale controllo rimasto programmato da versioni precedenti.
        val alarm = ctx.getSystemService(AlarmManager::class.java)
        alarm.cancel(PendingIntent.getBroadcast(ctx, 1, Intent(ctx, SvegliaReceiver::class.java).setAction(SCATTA),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT))
        Prefs(ctx).programmato = 0
    }

    /**
     * Quando disattivi Notte (widget o app): suoneria, vibrazione, Bluetooth secondo le opzioni e
     * apre WhatsApp con il messaggio pronto (lo invii tu).
     */
    fun fineNotte(ctx: Context): String {
        val prefs = Prefs(ctx)
        if (!prefs.sveglia) return ""
        val esiti = mutableListOf(suoneriaAlMassimo(ctx))
        if (prefs.waAttivo) {
            esiti += try { ctx.startActivity(AttesaSblocco.intentWhatsApp(ctx)); "WhatsApp aperto" }
            catch (e: Exception) { Log.w(TAG, e); AttesaSblocco.notificaMessaggio(ctx); "messaggio WhatsApp in notifica" }
        }
        return esiti.joinToString(" · ").also { prefs.ultimo = ora() + " · Fine notte: " + it }
    }

    /** Vero se in questo momento qualche app sta suonando con l'audio "sveglia" (la sveglia vera, non l'avviso). */
    fun svegliaSuona(ctx: Context): Boolean = try {
        ctx.getSystemService(AudioManager::class.java).activePlaybackConfigurations
            .any { it.audioAttributes.usage == android.media.AudioAttributes.USAGE_ALARM }
    } catch (e: Exception) { false }

    /** La sveglia è stata sentita: interviene una sola volta per sveglia (il "rimanda" non fa ripartire tutto). */
    fun svegliaSentita(ctx: Context) {
        val prefs = Prefs(ctx)
        if (System.currentTimeMillis() - prefs.ultimoScatto > 30 * 60_000L) {
            prefs.ultimoScatto = System.currentTimeMillis()
            intervieni(ctx)
            prefs.ultimaSveglia = ora() + " · sveglia sentita: intervento fatto"
        }
        programma(ctx)
    }

    /** Dopo un minuto di ascolto senza suono: era l'avviso dell'Orologio (o un orario sbagliato). */
    fun nessunaSveglia(ctx: Context) {
        val prossima = ctx.getSystemService(AlarmManager::class.java).nextAlarmClock?.triggerTime
        Prefs(ctx).ultimaSveglia = ora() + " · nessuna sveglia suonava (avviso dell'Orologio): ignorato" +
            (if (prossima != null) ", prossimo controllo alle " +
                java.text.SimpleDateFormat("HH:mm", java.util.Locale.ITALIAN).format(prossima) else "")
        programma(ctx)
    }

    /** Programma il prossimo giro di ascolto, subito dopo quello appena finito. */
    fun proseguiAscolto(ctx: Context, inizio: Long) {
        val alarm = ctx.getSystemService(AlarmManager::class.java)
        val pi = PendingIntent.getBroadcast(ctx, 2,
            Intent(ctx, SvegliaReceiver::class.java).setAction(RICONTROLLA).putExtra("inizio", inizio),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val t = System.currentTimeMillis() + 1_000L
        if (puoSveglieEsatte(ctx)) alarm.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, t, pi)
        else alarm.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, t, pi)
    }

    /** Le azioni della sveglia: suoneria, vibrazione, Bluetooth e, la mattina, il messaggio WhatsApp. */
    private fun intervieni(ctx: Context) {
        val prefs = Prefs(ctx)
        // la sveglia chiude la modalità "Notte" e rimette le regole di Non disturbare di prima
        if (SoloChiamate.attiva(ctx)) SoloChiamate.disattiva(ctx)
        if (prefs.sveglia) suoneriaAlMassimo(ctx)
        val adesso = java.util.Calendar.getInstance()
        val oggi = adesso.get(java.util.Calendar.DAY_OF_WEEK).toString()
        val mattino = adesso.get(java.util.Calendar.HOUR_OF_DAY) < prefs.waEntroOra
        if (prefs.sveglia && prefs.waAttivo && oggi in prefs.waGiorni && mattino) {
            try { AttesaSblocco.avvia(ctx) } catch (e: Exception) { Log.w(TAG, e); AttesaSblocco.notificaMessaggio(ctx) }
        }
    }

    fun ora(t: Long = System.currentTimeMillis()): String =
        java.text.SimpleDateFormat("EEE d/MM HH:mm", java.util.Locale.ITALIAN).format(t)
}
