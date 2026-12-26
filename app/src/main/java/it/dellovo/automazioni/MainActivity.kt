package it.dellovo.automazioni

import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import android.app.AlarmManager
import android.bluetooth.BluetoothManager
import android.content.ComponentName
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Typeface
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings
import android.util.TypedValue
import android.view.Gravity
import android.widget.Button
import android.widget.CheckBox
import android.widget.EditText
import android.text.InputType
import android.text.TextWatcher
import android.text.Editable
import android.widget.LinearLayout
import android.widget.RadioButton
import android.widget.RadioGroup
import android.widget.ScrollView
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast

/** Impostazioni: permessi, regola sveglia, regola auto. */
class MainActivity : Activity() {

    private lateinit var prefs: Prefs

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        prefs = Prefs(this)
        AttesaSblocco.creaCanali(this) // così Android chiede subito il permesso per le notifiche
    }

    override fun onResume() {
        super.onResume()
        Azioni.programma(this); Aggiornamenti.programma(this)
        disegna()
    }

    private fun dp(v: Int) = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v.toFloat(), resources.displayMetrics).toInt()

    private fun testo(s: String, size: Float = 15f, bold: Boolean = false, alpha: Float = 1f) = TextView(this).apply {
        text = s; textSize = size; this.alpha = alpha
        if (bold) setTypeface(typeface, Typeface.BOLD)
        setPadding(0, dp(4), 0, dp(4))
    }

    /** Sostituisce 🚪 nel testo con l'icona del cancello da auto, del colore e della misura del testo. */
    private fun TextView.iconaCancello() {
        val t = text.toString(); val i = t.indexOf("🚪"); if (i < 0) return
        val dr = getDrawable(R.drawable.ic_cancello)!!.mutate()
        val lato = (textSize * 1.25f).toInt()
        dr.setBounds(0, 0, lato, lato); dr.setTint(currentTextColor)
        text = android.text.SpannableString(t).apply {
            setSpan(android.text.style.ImageSpan(dr, android.text.style.DynamicDrawableSpan.ALIGN_BOTTOM), i, i + "🚪".length, 0)
        }
    }
    private fun bottone(s: String, azione: () -> Unit) = Button(this).apply { text = s; isAllCaps = false; setOnClickListener { azione() } }

    private fun permesso(col: LinearLayout, nome: String, ok: Boolean, spiegazione: String, azione: () -> Unit) {
        val riga = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding(0, dp(6), 0, dp(6)) }
        val info = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; layoutParams = LinearLayout.LayoutParams(0, -2, 1f) }
        info.addView(testo((if (ok) "✅ " else "⚠️ ") + nome, 15f, true))
        info.addView(testo(spiegazione, 13f, alpha = 0.7f))
        riga.addView(info)
        if (!ok) riga.addView(bottone("Attiva", azione))
        col.addView(riga)
    }

    private fun btOk() = Build.VERSION.SDK_INT < 31 ||
        checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED

    private fun batteriaOk() = getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(packageName)

    private var pagina = "home"
    private var paginaMostrata = ""
    private var scroller: ScrollView? = null

    override fun onBackPressed() {
        if (pagina != "home") { pagina = "home"; disegna() } else @Suppress("DEPRECATION") super.onBackPressed()
    }

    private val ORO = 0xFFD4AF37.toInt()
    private val GRIGIO = 0xFF9E9E9E.toInt()

    private fun scheda() = android.graphics.drawable.GradientDrawable().apply { setColor(0xFF1C1C1C.toInt()); cornerRadius = dp(16).toFloat() }

    /** Permessi che mancano (nome). */
    /** Nome dell'app che ha comunicato ad Android la "prossima sveglia". */
    private fun chiSveglia(): String? = try {
        val pkg = getSystemService(AlarmManager::class.java).nextAlarmClock?.showIntent?.creatorPackage
        if (pkg == null) null else try {
            packageManager.getApplicationLabel(packageManager.getApplicationInfo(pkg, 0)).toString()
        } catch (e: Exception) { pkg }
    } catch (e: Exception) { null }

    private fun permessiMancanti(): List<String> {
        val m = mutableListOf<String>()
        if (!Azioni.puoSveglieEsatte(this)) m += "Sveglie e promemoria"
        if (!Azioni.haNonDisturbare(this)) m += "Non disturbare"
        if (!btOk()) m += "Bluetooth"
        if (!Azioni.puoScrivereImpostazioni(this)) m += "Modifica impostazioni"
        if (prefs.waAttivo && !Settings.canDrawOverlays(this)) m += "Mostra sopra altre app"
        if (!batteriaOk()) m += "Batteria"
        if (!Azioni.haImpostazioniProtette(this)) m += "Impostazioni protette"
        if (prefs.luoghiAttivo && !Luoghi.haPosizioneSempre(this)) m += "Posizione sempre"
        return m
    }

    /** Riga della pagina principale: icona, nome, descrizione, stato, freccia. */
    private fun riga(col: LinearLayout, icona: String, nome: String, desc: String, stato: String?, attiva: Boolean, apri: String) {
        val r = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(16), dp(14), dp(14), dp(14)); background = scheda()
            layoutParams = LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(10) }
            setOnClickListener { pagina = apri; disegna() }
        }
        r.addView(TextView(this).apply { text = icona; textSize = 24f; setPadding(0, 0, dp(14), 0) })
        val info = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; layoutParams = LinearLayout.LayoutParams(0, -2, 1f) }
        info.addView(TextView(this).apply { text = nome; textSize = 18f; setTypeface(typeface, Typeface.BOLD); setTextColor(0xFFFFFFFF.toInt()) })
        info.addView(TextView(this).apply { text = desc; textSize = 14f; setTextColor(0xFFBDBDBD.toInt()) })
        r.addView(info)
        if (stato != null) r.addView(TextView(this).apply {
            text = stato; textSize = 14f; setTypeface(typeface, Typeface.BOLD); setTextColor(if (attiva) ORO else GRIGIO); setPadding(dp(8), 0, dp(8), 0)
        })
        r.addView(TextView(this).apply { text = "›"; textSize = 26f; setTextColor(GRIGIO) })
        col.addView(r)
    }

    private fun home(col: LinearLayout) {
        col.addView(testo("Automazioni", 26f, true).apply { setTextColor(ORO); setPadding(0, 0, 0, dp(12)) })
        val ult = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; setPadding(dp(16), dp(12), dp(16), dp(12)); background = scheda()
            layoutParams = LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(18) }
        }
        ult.addView(TextView(this).apply { text = "Ultimo intervento"; textSize = 13f; setTextColor(GRIGIO) })
        ult.addView(TextView(this).apply { text = prefs.ultimo.ifEmpty { "Nessuno ancora" }; textSize = 16f; setTextColor(0xFFFFFFFF.toInt()) })
        col.addView(ult)
        val prossima = getSystemService(AlarmManager::class.java).nextAlarmClock?.triggerTime
        val az = listOfNotNull("media".takeIf { prefs.autoMedia }, "suoneria".takeIf { prefs.autoSuoneria }, "vibrazione".takeIf { prefs.autoVibrazione })
        riga(col, "🚗", "Auto", if (!prefs.auto) "Spenta" else if (prefs.dispositivi.isEmpty()) "Scegli il Bluetooth dell'auto" else az.joinToString(", ").replaceFirstChar { it.uppercase() },
            if (prefs.auto) "ON" else "OFF", prefs.auto, "auto")
        val notte = SoloChiamate.attiva(this)
        riga(col, "🌙", "Notte", when { !prefs.notteAbilitata -> "Funzione disattivata"; notte -> "Attiva"; prefs.sveglia -> "Spenta · al risveglio: azioni del mattino"; else -> "Spenta" },
            if (notte) "ON" else "OFF", notte, "notte")
        riga(col, "🏠", "Casa", prefs.casa.ifBlank { "Indirizzo da inserire" }, null, false, "casa")
        val nLuoghi = Luoghi.ELENCO.count { Luoghi.luogo(this, it.first).impostato }
        riga(col, "📍", "Luoghi", if (!prefs.luoghiAttivo) "Spenti" else if (nLuoghi == 0) "Imposta Casa e Lavoro" else Luoghi.ultimo(this).ifEmpty { "Quando scendi dall'auto" },
            if (prefs.luoghiAttivo) "ON" else "OFF", prefs.luoghiAttivo, "luoghi")
        val aggOk = prefs.aggAttivo && prefs.ghToken.isNotBlank()
        riga(col, "🔄", "Aggiornamenti", when { !prefs.aggAttivo -> "Spenti"; prefs.ghToken.isBlank() -> "Manca il token GitHub"; prefs.aggProssimo > 0 -> "Prossimo: " + Azioni.ora(prefs.aggProssimo); else -> "" },
            if (aggOk) "ON" else "OFF", aggOk, "aggiornamenti")
        val manca = permessiMancanti()
        riga(col, if (manca.isEmpty()) "✅" else "⚠️", "Permessi", if (manca.isEmpty()) "Tutti a posto" else "Da dare: " + manca.joinToString(", "), null, false, "permessi")
    }

    @SuppressLint("BatteryLife")
    private fun disegna() {
        val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(18), dp(24), dp(18), dp(32)) }
        if (pagina != "home") {
            val titoli = mapOf("auto" to "🚗 Auto", "notte" to "🌙 Notte", "casa" to "🏠 Casa", "luoghi" to "📍 Luoghi", "aggiornamenti" to "🔄 Aggiornamenti", "permessi" to "Permessi")
            col.addView(TextView(this).apply {
                text = "‹  Automazioni"; textSize = 16f; setTextColor(ORO); setPadding(0, dp(4), 0, dp(10))
                setOnClickListener { pagina = "home"; disegna() }
            })
            col.addView(testo(titoli[pagina] ?: "", 24f, true).apply { setPadding(0, 0, 0, dp(10)) })
        }
        when (pagina) {
        "home" -> home(col)
        "permessi" -> {
            // ---- Permessi
            if (Build.VERSION.SDK_INT >= 31) permesso(col, "Sveglie e promemoria", Azioni.puoSveglieEsatte(this),
                "Serve per intervenire esattamente all'ora della sveglia.") {
                startActivity(Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:$packageName")))
            }
            permesso(col, "Accesso a Non disturbare", Azioni.haNonDisturbare(this),
                "Serve per togliere il silenzioso e la modalità Non disturbare quando suona la sveglia.") {
                startActivity(Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS))
            }
            if (Build.VERSION.SDK_INT >= 31) permesso(col, "Dispositivi nelle vicinanze (Bluetooth)", btOk(),
                "Serve per riconoscere quando si collega l'auto e per accendere il Bluetooth alla sveglia.") {
                requestPermissions(arrayOf(Manifest.permission.BLUETOOTH_CONNECT), 1)
            }
            permesso(col, "Modifica impostazioni di sistema", Azioni.puoScrivereImpostazioni(this),
                "Serve per attivare la vibrazione insieme alla suoneria.") {
                startActivity(Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, Uri.parse("package:$packageName")))
            }
            if (prefs.waAttivo) permesso(col, "Mostra sopra altre app", Settings.canDrawOverlays(this),
                "Serve per aprire WhatsApp da solo al primo sblocco dopo la sveglia.") {
                startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")))
            }
            permesso(col, "Impostazioni protette (Posizione)", Azioni.haImpostazioniProtette(this),
                "Serve per spegnere la Posizione con Notte e accenderla con il widget Casa. Si dà una volta da Shizuku/aShell o da PC con: " +
                "pm grant it.dellovo.automazioni android.permission.WRITE_SECURE_SETTINGS") {
                val cm = getSystemService(android.content.ClipboardManager::class.java)
                cm.setPrimaryClip(android.content.ClipData.newPlainText("comando", "pm grant it.dellovo.automazioni android.permission.WRITE_SECURE_SETTINGS"))
                Toast.makeText(this, "Comando copiato: incollalo in aShell You", Toast.LENGTH_LONG).show()
            }
            permesso(col, "Batteria senza restrizioni", batteriaOk(),
                "Evita che il telefono blocchi l'app quando è in background.") {
                startActivity(Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:$packageName")))
            }
            if (Build.MANUFACTURER.equals("Xiaomi", true) || Build.MANUFACTURER.equals("Redmi", true) || Build.MANUFACTURER.equals("POCO", true)) {
                col.addView(testo("Xiaomi: attiva anche \"Avvio automatico\" per questa app, altrimenti dopo un riavvio non funziona.", 13f, alpha = 0.8f))
                if (prefs.waAttivo) {
                    col.addView(testo("Xiaomi: per aprire WhatsApp allo sblocco, in \"Altre autorizzazioni\" attiva \"Apri nuove finestre in esecuzione in background\" e \"Mostra sulla schermata di blocco\".", 13f, alpha = 0.8f))
                    col.addView(bottone("Apri Altre autorizzazioni") {
                        val miui = Intent("miui.intent.action.APP_PERM_EDITOR")
                            .setClassName("com.miui.securitycenter", "com.miui.permcenter.permissions.PermissionsEditorActivity")
                            .putExtra("extra_pkgname", packageName)
                        try { startActivity(miui) } catch (e: Exception) {
                            startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName")))
                        }
                    })
                }
                col.addView(bottone("Apri Avvio automatico") {
                    val miui = Intent().setComponent(ComponentName("com.miui.securitycenter", "com.miui.permcenter.autostart.AutoStartManagementActivity"))
                    try { startActivity(miui) } catch (e: Exception) {
                        startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName")))
                    }
                })
            }

        }
        "aggiornamenti" -> {
            // ---- Aggiornamenti app
            col.addView(Switch(this).apply {
                text = "Avvia gli aggiornamenti su GitHub"; isChecked = prefs.aggAttivo; setTypeface(typeface, Typeface.BOLD)
                setOnCheckedChangeListener { _, v -> prefs.aggAttivo = v; Aggiornamenti.programma(this@MainActivity); disegna() }
            })
            col.addView(testo("Scegli per ogni app orari e giorni. Il widget 🔄 Aggiorna le avvia subito tutte. " +
                "Serve il telefono acceso e connesso.", 13f, alpha = 0.7f))
            for (app in Aggiornamenti.APP) orariApp(col, app)
            col.addView(testo("Token GitHub (resta solo su questo telefono)", 13f, alpha = 0.8f))
            col.addView(campo(prefs.ghToken, "github_pat_…", InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD) {
                prefs.ghToken = it.trim(); Aggiornamenti.programma(this)
            })
            if (prefs.aggAttivo && prefs.ghToken.isNotBlank() && prefs.aggProssimo > 0)
                col.addView(testo("Prossimo avvio: " + Azioni.ora(prefs.aggProssimo) + " (" + prefs.aggProssimeApp + ")", 14f, alpha = 0.8f))
            col.addView(bottone("Aggiorna ora") {
                sendBroadcast(Intent(this, AggiornaReceiver::class.java).setAction(Aggiornamenti.ORA))
                Toast.makeText(this, "Avvio in corso…", Toast.LENGTH_SHORT).show()
            })
            if (prefs.aggUltimo.isNotEmpty()) col.addView(testo("Ultimo: " + prefs.aggUltimo, 13f, alpha = 0.8f))

        }
        "casa" -> {
            // ---- Casa
            col.addView(testo("Un tocco sul widget 🏠 Casa accende la Posizione e avvia la navigazione in auto con Google Maps verso questo indirizzo " +
                "(tieni premuto sulla Home → Widget → Automazioni → Casa).", 13f, alpha = 0.7f))
            col.addView(campo(prefs.casa, "Via, numero, città", InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_POSTAL_ADDRESS or InputType.TYPE_TEXT_FLAG_CAP_WORDS) { prefs.casa = it })
            col.addView(bottone("Prova") { startActivity(Intent(this, VaiACasa::class.java)) })

        }
        "notte" -> {
            // ---- Notte
            col.addView(Switch(this).apply {
                text = "Usa la funzione Notte"; isChecked = prefs.notteAbilitata; setTypeface(typeface, Typeface.BOLD)
                setOnCheckedChangeListener { _, v ->
                    prefs.notteAbilitata = v
                    if (!v && SoloChiamate.attiva(this@MainActivity)) SoloChiamate.disattiva(this@MainActivity)
                    SoloChiamate.aggiornaWidget(this@MainActivity); disegna()
                }
            })
            if (prefs.notteAbilitata) {
            col.addView(testo("Si attiva e disattiva dal widget \"Notte\" o da qui; si disattiva anche quando ti colleghi all'auto.", 13f, alpha = 0.7f))
            col.addView(testo("Quando attivi Notte", 18f, true).apply { setPadding(0, dp(12), 0, dp(4)) })
            col.addView(CheckBox(this).apply {
                text = "Cambia suoni di chiamate e notifiche"; isChecked = prefs.notteMute
                setOnCheckedChangeListener { _, v -> prefs.notteMute = v; disegna() }
            })
            if (prefs.notteMute) sceltaAudio(col, prefs.notteChiamate, prefs.notteNotifiche) { c, n -> prefs.notteChiamate = c; prefs.notteNotifiche = n }
            col.addView(CheckBox(this).apply {
                text = "Spegni il Bluetooth (si riaccende quando Notte finisce, se era acceso)"; isChecked = prefs.notteBluetooth
                setOnCheckedChangeListener { _, v -> prefs.notteBluetooth = v }
            })
            col.addView(CheckBox(this).apply {
                text = "Spegni la Posizione (resta spenta)" + if (Azioni.haImpostazioniProtette(this@MainActivity)) "" else " – manca il permesso"; isChecked = prefs.nottePosizione
                setOnCheckedChangeListener { _, v -> prefs.nottePosizione = v }
            })
            col.addView(testo("Con le notifiche mute sveglie, musica e navigazione funzionano normalmente.", 12f, alpha = 0.7f))
            col.addView(testo(if (SoloChiamate.attiva(this)) "Stato: 🌙 Notte" else "Stato: 🔔 Normale", 15f, true))
            col.addView(bottone(if (SoloChiamate.attiva(this)) "Disattiva" else "Attiva") {
                Toast.makeText(this, SoloChiamate.cambia(this), Toast.LENGTH_LONG).show(); disegna()
            })
            col.addView(testo("Al risveglio", 18f, true).apply { setPadding(0, dp(20), 0, dp(4)) })
            col.addView(Switch(this).apply {
                text = "Quando disattivi Notte (al risveglio)"; isChecked = prefs.sveglia; setTypeface(typeface, Typeface.BOLD)
                setOnCheckedChangeListener { _, v -> prefs.sveglia = v; disegna() }
            })
            if (prefs.sveglia) {
                col.addView(CheckBox(this).apply {
                    text = "Suoneria al massimo (toglie silenzioso e Non disturbare)"; isChecked = prefs.svSuoneria
                    setOnCheckedChangeListener { _, v -> prefs.svSuoneria = v }
                })
                col.addView(CheckBox(this).apply {
                    text = "Vibrazione insieme alla suoneria"; isChecked = prefs.svVibrazione
                    setOnCheckedChangeListener { _, v -> prefs.svVibrazione = v }
                })
                col.addView(CheckBox(this).apply {
                    text = "Accendi il Bluetooth"; isChecked = prefs.svBluetooth
                    setOnCheckedChangeListener { _, v -> prefs.svBluetooth = v }
                })
                col.addView(CheckBox(this).apply {
                    text = "Apri WhatsApp con un messaggio pronto"; isChecked = prefs.waAttivo
                    setOnCheckedChangeListener { _, v -> prefs.waAttivo = v; disegna() }
                })
                if (prefs.waAttivo) whatsapp(col)
            }
            col.addView(bottone("Prova le azioni del risveglio") { Toast.makeText(this, Azioni.fineNotte(this).ifEmpty { "Azioni del risveglio spente" }, Toast.LENGTH_LONG).show(); disegna() })

            } else col.addView(testo("Disattivata: il widget Notte non fa nulla.", 14f, alpha = 0.7f))
        }
        "luoghi" -> paginaLuoghi(col)
        "auto" -> {
            // ---- Regola auto
            col.addView(Switch(this).apply {
                text = "Attiva quando si collega l'auto"; isChecked = prefs.auto; setTypeface(typeface, Typeface.BOLD)
                setOnCheckedChangeListener { _, v -> prefs.auto = v; disegna() }
            })
            if (!prefs.auto) {
                col.addView(testo("Disattivata", 14f, alpha = 0.7f))
            } else {
                col.addView(CheckBox(this).apply {
                    text = "Volume dei media al massimo"; isChecked = prefs.autoMedia
                    setOnCheckedChangeListener { _, v -> prefs.autoMedia = v }
                })
                col.addView(CheckBox(this).apply {
                    text = "Suoneria al massimo (toglie silenzioso e Non disturbare)"; isChecked = prefs.autoSuoneria
                    setOnCheckedChangeListener { _, v -> prefs.autoSuoneria = v }
                })
                col.addView(CheckBox(this).apply {
                    text = "Vibrazione insieme alla suoneria"; isChecked = prefs.autoVibrazione
                    setOnCheckedChangeListener { _, v -> prefs.autoVibrazione = v }
                })
            }
            if (prefs.auto && !btOk()) {
                col.addView(testo("Dai il permesso Bluetooth qui sopra per scegliere l'auto.", 14f, alpha = 0.8f))
            } else if (prefs.auto) {
                col.addView(testo("Scegli il Bluetooth dell'auto (dispositivi già associati):", 14f, alpha = 0.8f))
                val associati = try {
                    getSystemService(BluetoothManager::class.java).adapter?.bondedDevices?.toList() ?: emptyList()
                } catch (e: SecurityException) { emptyList() }
                if (associati.isEmpty()) col.addView(testo("Nessun dispositivo associato (o Bluetooth spento).", 14f, alpha = 0.7f))
                for (d in associati.sortedBy { try { it.name ?: "" } catch (e: SecurityException) { "" } }) {
                    val nome = try { d.name } catch (e: SecurityException) { null } ?: d.address
                    col.addView(CheckBox(this).apply {
                        text = nome; isChecked = d.address in prefs.dispositivi
                        setOnCheckedChangeListener { _, v ->
                            prefs.dispositivi = if (v) prefs.dispositivi + d.address else prefs.dispositivi - d.address
                        }
                    })
                }
            }
            col.addView(bottone("Prova ora") { Toast.makeText(this, Azioni.azioniAuto(this), Toast.LENGTH_LONG).show(); disegna() })

        }
        }
        // stessa pagina: resta allo stesso punto dello scorrimento
        val y = if (pagina == paginaMostrata) scroller?.scrollY ?: 0 else 0
        paginaMostrata = pagina
        scroller = ScrollView(this).apply { addView(col); isFillViewport = true; setBackgroundColor(0xFF111111.toInt()) }
        setContentView(scroller)
        scroller?.post { scroller?.scrollTo(0, y) }
    }

    /** Due scelte: chiamate (telefono e WhatsApp) e notifiche; le coppie impossibili vengono aggiustate. */
    private fun sceltaAudio(col: LinearLayout, chiamate: Int, notifiche: Int, salva: (Int, Int) -> Unit) {
        fun gruppo(titolo: String, voci: List<String>, scelta: Int, base: Int, cambia: (Int) -> Unit) {
            col.addView(testo(titolo, 14f, true).apply { setPadding(dp(8), dp(6), 0, 0) })
            val g = RadioGroup(this).apply { orientation = RadioGroup.HORIZONTAL; setPadding(dp(4), 0, 0, 0) }
            voci.forEachIndexed { i, t -> g.addView(RadioButton(this).apply { text = t; id = base + i; isChecked = scelta == i; textSize = 14f }) }
            g.setOnCheckedChangeListener { _, cid -> cambia(cid - base) }
            col.addView(g)
        }
        gruppo("Chiamate (telefono e WhatsApp)", Audio.CHIAMATE, chiamate, 2000) { c ->
            val (nc, nn) = Audio.aggiusta(c, notifiche, true); salva(nc, nn)
            if (nn != notifiche) Toast.makeText(this, "Notifiche adattate: suoneria e notifiche hanno lo stesso volume", Toast.LENGTH_LONG).show()
            disegna()
        }
        gruppo("Notifiche e messaggi (anche WhatsApp)", Audio.NOTIFICHE, notifiche, 3000) { n ->
            val (nc, nn) = Audio.aggiusta(chiamate, n, false); salva(nc, nn)
            if (nc != chiamate) Toast.makeText(this, "Chiamate adattate: suoneria e notifiche hanno lo stesso volume", Toast.LENGTH_LONG).show()
            disegna()
        }
        col.addView(testo("Sveglie, musica e navigatore funzionano sempre. Sul tuo telefono suoneria e notifiche hanno lo stesso volume: " +
            "le notifiche non possono suonare più delle chiamate, e con la suoneria attiva le notifiche o suonano o sono mute.", 12f, alpha = 0.65f))
    }

    private fun paginaLuoghi(col: LinearLayout) {
        col.addView(Switch(this).apply {
            text = "Quando scendi dall'auto, capisci dove sei"; isChecked = prefs.luoghiAttivo; setTypeface(typeface, Typeface.BOLD)
            setOnCheckedChangeListener { _, v -> prefs.luoghiAttivo = v; disegna() }
        })
        col.addView(testo("Quando il telefono si scollega dal Bluetooth dell'auto, Automazioni accende per poco la Posizione, " +
            "capisce dove sei e, se sei a Casa o al Lavoro, imposta i suoni scelti qui sotto. Poi rispegne la Posizione, se era spenta. " +
            "I luoghi restano solo su questo telefono.", 13f, alpha = 0.7f))
        if (!prefs.luoghiAttivo) return
        if (!Luoghi.haPosizioneSempre(this)) {
            col.addView(testo("⚠️ Serve il permesso \"Posizione: consenti sempre\"", 15f, true))
            col.addView(bottone("Dai il permesso") {
                if (!Luoghi.haPosizione(this)) requestPermissions(arrayOf(android.Manifest.permission.ACCESS_FINE_LOCATION, android.Manifest.permission.ACCESS_COARSE_LOCATION), 90)
                else if (android.os.Build.VERSION.SDK_INT >= 29) {
                    Toast.makeText(this, "Scegli \"Consenti sempre\"", Toast.LENGTH_LONG).show()
                    requestPermissions(arrayOf(android.Manifest.permission.ACCESS_BACKGROUND_LOCATION), 91)
                }
            })
        }
        if (Luoghi.ultimo(this).isNotEmpty()) col.addView(testo("Ultimo: " + Luoghi.ultimo(this), 14f, alpha = 0.85f))
        for ((id, nome) in Luoghi.ELENCO) luogoBox(col, id, nome)
        boxHomeAssistant(col)
        col.addView(bottone("Prova ora: dove sono?") {
            Toast.makeText(this, "Cerco dove sei…", Toast.LENGTH_SHORT).show()
            Luoghi.cercaPosizione(this, 60_000L) { loc ->
                val l = loc
                val msg = if (l == null) "Posizione non trovata" else {
                    val vicini = Luoghi.ELENCO.mapNotNull { (id, n) -> val x = Luoghi.luogo(this, id); if (!x.impostato) null else {
                        val d = FloatArray(1); android.location.Location.distanceBetween(l.latitude, l.longitude, x.lat, x.lon, d); "$n a ${d[0].toInt()} m" } }
                    if (vicini.isEmpty()) "Posizione trovata (precisione ${l.accuracy.toInt()} m)" else vicini.joinToString(" · ")
                }
                Toast.makeText(this, msg, Toast.LENGTH_LONG).show()
            }
        })
    }

    /** Indirizzo, entità e token di Home Assistant per il cancello (solo su questo telefono). */
    private fun boxHomeAssistant(col: LinearLayout) {
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; setPadding(dp(14), dp(10), dp(14), dp(12)); background = scheda()
            layoutParams = LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(12) }
        }
        box.addView(testo("🚪 Home Assistant (cancello)", 17f, true).apply { setTextColor(ORO); iconaCancello() })
        box.addView(testo("Serve per \"Attiva il cancello\". Indirizzo e token restano solo su questo telefono.", 13f, alpha = 0.7f))
        box.addView(testo("Indirizzo (come nell'app Companion)", 13f, alpha = 0.8f))
        box.addView(campo(prefs.haUrl, "https://xxxx.ui.nabu.casa", InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI) { prefs.haUrl = it })
        box.addView(testo("Entità dello switch del cancello", 13f, alpha = 0.8f))
        box.addView(campo(prefs.haEntita, "switch.cancello", InputType.TYPE_CLASS_TEXT) { prefs.haEntita = it })
        box.addView(testo("Attesa prima di attivarlo, in secondi (0 = subito). Intanto c'è una schermata con il pulsante Annulla.", 13f, alpha = 0.8f))
        box.addView(campo(prefs.haAttesa.toString(), "30", InputType.TYPE_CLASS_NUMBER) { v -> v.toIntOrNull()?.takeIf { it in 0..600 }?.let { prefs.haAttesa = it } })
        box.addView(testo("Attesa dopo lo scollegamento dall'auto, in secondi (se l'autoradio si ricollega subito non succede nulla)", 13f, alpha = 0.8f))
        box.addView(campo(prefs.attesaScollegamento.toString(), "12", InputType.TYPE_CLASS_NUMBER) { v -> v.toIntOrNull()?.takeIf { it in 0..120 }?.let { prefs.attesaScollegamento = it } })
        box.addView(testo("Prima del cancello spegni (lascia vuoto per niente)", 13f, alpha = 0.8f))
        box.addView(campo(prefs.haPrima, "input_boolean.arresta", InputType.TYPE_CLASS_TEXT) { prefs.haPrima = it })
        box.addView(testo("Token di lunga durata (Profilo → Sicurezza → Token di accesso a lunga durata)", 13f, alpha = 0.8f))
        box.addView(campo(prefs.haToken, "incolla qui il token", InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD) { prefs.haToken = it })
        box.addView(testo("Schermata intera durante l'attesa (accende lo schermo):", 13f, alpha = 0.8f))
        val fsi = android.os.Build.VERSION.SDK_INT < 34 ||
            getSystemService(android.app.NotificationManager::class.java).canUseFullScreenIntent()
        box.addView(testo((if (fsi) "✅" else "❌") + " Notifiche a schermo intero   " +
            (if (Settings.canDrawOverlays(this)) "✅" else "❌") + " Mostra sopra altre app", 13f))
        if (!fsi) box.addView(bottone("Consenti le notifiche a schermo intero") {
            try { startActivity(Intent("android.settings.MANAGE_APP_USE_FULL_SCREEN_INTENT", Uri.parse("package:$packageName"))) }
            catch (e: Exception) { startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName"))) }
        })
        if (!Settings.canDrawOverlays(this)) box.addView(bottone("Consenti \"Mostra sopra altre app\"") {
            startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")))
        })
        box.addView(bottone("Xiaomi: altre autorizzazioni (schermata di blocco, finestre in background)") {
            try { startActivity(Intent("miui.intent.action.APP_PERM_EDITOR").putExtra("extra_pkgname", packageName)) }
            catch (e: Exception) { startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName"))) }
        })
        box.addView(bottone("Prova la schermata (10 secondi, il cancello NON si muove)") {
            CancelloActivity.segna(this, System.currentTimeMillis() + 10_000L, "Prova"); startActivity(CancelloActivity.intent(this)); HomeAssistant.suona(this)
        })
        box.addView(bottone("Prova: attiva il cancello adesso") {
            android.app.AlertDialog.Builder(this).setTitle("Attivare il cancello?")
                .setMessage("Il cancello si muoverà davvero (apre o chiude).")
                .setPositiveButton("Attiva") { _, _ ->
                    Thread { val esito = HomeAssistant.attivaCancello(this); runOnUiThread { Toast.makeText(this, esito, Toast.LENGTH_LONG).show() } }.start()
                }.setNegativeButton("Annulla", null).show()
        })
        col.addView(box)
    }

    private fun luogoBox(col: LinearLayout, id: String, nome: String) {
        val l = Luoghi.luogo(this, id)
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; setPadding(dp(14), dp(10), dp(14), dp(12)); background = scheda()
            layoutParams = LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(12) }
        }
        box.addView(Switch(this).apply {
            text = nome; textSize = 18f; isChecked = l.attivo; setTypeface(typeface, Typeface.BOLD); setTextColor(ORO)
            setOnCheckedChangeListener { _, v -> l.attivo = v; disegna() }
        })
        box.addView(testo(if (l.impostato) "Posizione salvata · raggio ${l.raggio} m" else "Posizione non impostata", 14f, alpha = 0.85f))
        val r1 = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        r1.addView(bottone("Sono qui adesso") {
            Toast.makeText(this, "Cerco dove sei…", Toast.LENGTH_SHORT).show()
            Luoghi.cercaPosizione(this, 60_000L) { loc ->
                if (loc == null) Toast.makeText(this, "Posizione non trovata: riprova all'aperto", Toast.LENGTH_LONG).show()
                else { l.lat = loc.latitude; l.lon = loc.longitude; Toast.makeText(this, "$nome salvato (precisione ${loc.accuracy.toInt()} m)", Toast.LENGTH_LONG).show() }
                disegna()
            }
        }.apply { layoutParams = LinearLayout.LayoutParams(0, -2, 1f) })
        r1.addView(bottone("Da indirizzo") {
            val campo = EditText(this).apply { hint = "Via, numero, città"; if (id == "casa") setText(prefs.casa) }
            android.app.AlertDialog.Builder(this).setTitle(nome).setView(campo)
                .setPositiveButton("Cerca") { _, _ ->
                    val testoInd = campo.text.toString()
                    Thread {
                        val ris = try { @Suppress("DEPRECATION") android.location.Geocoder(this).getFromLocationName(testoInd, 1)?.firstOrNull() } catch (e: Exception) { null }
                        runOnUiThread {
                            if (ris == null) Toast.makeText(this, "Indirizzo non trovato", Toast.LENGTH_LONG).show()
                            else { l.lat = ris.latitude; l.lon = ris.longitude; Toast.makeText(this, "$nome salvato", Toast.LENGTH_LONG).show() }
                            disegna()
                        }
                    }.start()
                }.setNegativeButton("Annulla", null).show()
        }.apply { layoutParams = LinearLayout.LayoutParams(0, -2, 1f) })
        box.addView(r1)
        box.addView(testo("Raggio in metri", 13f, alpha = 0.8f))
        box.addView(campo(l.raggio.toString(), "150", InputType.TYPE_CLASS_NUMBER) { v -> v.toIntOrNull()?.takeIf { it in 30..2000 }?.let { l.raggio = it } })
        box.addView(testo("Quando arrivi", 15f, true).apply { setPadding(0, dp(8), 0, 0) })
        box.addView(CheckBox(this).apply { text = "Cambia suoni di chiamate e notifiche"; isChecked = l.cambiaSuoni; setOnCheckedChangeListener { _, v -> l.cambiaSuoni = v; disegna() } })
        if (l.cambiaSuoni) sceltaAudio(box, l.chiamate, l.notifiche) { c, n -> l.chiamate = c; l.notifiche = n }
        box.addView(CheckBox(this).apply {
            text = "Spegni la Posizione (anche se era accesa)"; isChecked = l.posOff
            setOnCheckedChangeListener { _, v -> l.posOff = v }
        })
        box.addView(CheckBox(this).apply {
            text = "🚪 Attiva il cancello (Home Assistant)" + if (HomeAssistant.configurato(this@MainActivity)) "" else " – da configurare qui sotto"
            iconaCancello()
            isChecked = l.cancello
            setOnCheckedChangeListener { _, v -> l.cancello = v; disegna() }
        })
        if (l.cancello) {
            box.addView(testo("Raggio per il cancello, in metri (solo con posizione precisa entro ${Luoghi.PRECISIONE_CANCELLO.toInt()} m)", 13f, alpha = 0.8f))
            box.addView(campo(l.raggioCancello.toString(), "80", InputType.TYPE_CLASS_NUMBER) { v -> v.toIntOrNull()?.takeIf { it in 20..2000 }?.let { l.raggioCancello = it } })
            box.addView(CheckBox(this).apply {
                text = "🚗 Anche quando parto: collegato all'auto, se sono qui, attivalo appena esco dal raggio"
                isChecked = l.cancelloPartenza
                setOnCheckedChangeListener { _, v -> l.cancelloPartenza = v }
            })
        }
        col.addView(box)
    }

    /** Riquadro di un'app: orari (tocco per togliere, + per aggiungere) e giorni della settimana. */
    private fun orariApp(col: LinearLayout, app: Aggiornamenti.App) {
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; setPadding(dp(14), dp(10), dp(14), dp(12)); background = scheda()
            layoutParams = LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(10) }
        }
        box.addView(testo(app.nome, 17f, true).apply { setTextColor(ORO) })
        val ore = Aggiornamenti.orari(this, app)
        val righe = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        var r: LinearLayout? = null
        (ore.map { it } + listOf(-1)).forEachIndexed { i, m ->
            if (i % 3 == 0) { r = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }; righe.addView(r) }
            val b = Button(this).apply {
                isAllCaps = false; textSize = 15f
                layoutParams = LinearLayout.LayoutParams(0, -2, 1f).apply { setMargins(dp(2), dp(2), dp(2), dp(2)) }
                if (m >= 0) {
                    text = Aggiornamenti.fmt(m) + "  ✕"
                    setOnClickListener {
                        Aggiornamenti.salvaOrari(this@MainActivity, app, ore - m); Aggiornamenti.programma(this@MainActivity); disegna()
                    }
                } else {
                    text = "+ Orario"; setTextColor(ORO)
                    setOnClickListener {
                        android.app.TimePickerDialog(this@MainActivity, { _, h, mm ->
                            Aggiornamenti.salvaOrari(this@MainActivity, app, ore + (h * 60 + mm)); Aggiornamenti.programma(this@MainActivity); disegna()
                        }, 8, 0, true).show()
                    }
                }
            }
            r!!.addView(b)
        }
        // completa l'ultima riga per tenere le colonne allineate
        val resto = (ore.size + 1) % 3
        if (resto != 0) repeat(3 - resto) { r!!.addView(android.view.View(this).apply { layoutParams = LinearLayout.LayoutParams(0, 1, 1f) }) }
        box.addView(righe)
        if (ore.isEmpty()) box.addView(testo("Nessun orario: non si aggiorna da sola", 13f, alpha = 0.7f))
        val gg = Aggiornamenti.giorni(this, app)
        val nomi = listOf(2 to "L", 3 to "M", 4 to "M", 5 to "G", 6 to "V", 7 to "S", 1 to "D")
        val giorniRiga = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; setPadding(0, dp(6), 0, 0) }
        for ((g, n) in nomi) giorniRiga.addView(TextView(this).apply {
            text = n; textSize = 15f; gravity = Gravity.CENTER; setTypeface(typeface, Typeface.BOLD)
            val on = g in gg
            setTextColor(if (on) 0xFF111111.toInt() else GRIGIO)
            background = android.graphics.drawable.GradientDrawable().apply {
                shape = android.graphics.drawable.GradientDrawable.OVAL
                if (on) setColor(ORO) else { setColor(0xFF2A2A2A.toInt()) }
            }
            layoutParams = LinearLayout.LayoutParams(dp(36), dp(36)).apply { setMargins(dp(2), 0, dp(2), 0) }
            setOnClickListener {
                Aggiornamenti.salvaGiorni(this@MainActivity, app, if (on) gg - g else gg + g); Aggiornamenti.programma(this@MainActivity); disegna()
            }
        })
        box.addView(giorniRiga)
        col.addView(box)
    }

    private fun campo(valore: String, suggerimento: String, tipo: Int, salva: (String) -> Unit) = EditText(this).apply {
        setText(valore); hint = suggerimento; inputType = tipo
        addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun afterTextChanged(e: Editable?) { salva(e?.toString() ?: "") }
        })
    }

    /** Impostazioni del messaggio WhatsApp: contatto, testo, giorni, prove. */
    private fun whatsapp(col: LinearLayout) {
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(32), 0, 0, dp(8)) }
        box.addView(testo("Contatto", 13f, alpha = 0.8f))
        box.addView(testo(if (prefs.waNumero.isBlank()) "Nessuno: WhatsApp ti farà scegliere a chi mandarlo"
            else (if (prefs.waNome.isNotBlank()) "${prefs.waNome} · " else "") + prefs.waNumero, 15f, true))
        val riga = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        riga.addView(bottone("Scegli dalla rubrica") {
            try {
                startActivityForResult(Intent(Intent.ACTION_PICK).setType(android.provider.ContactsContract.CommonDataKinds.Phone.CONTENT_TYPE), 77)
            } catch (e: Exception) { Toast.makeText(this, "Rubrica non disponibile", Toast.LENGTH_LONG).show() }
        })
        if (prefs.waNumero.isNotBlank()) riga.addView(bottone("Togli") { prefs.waNumero = ""; prefs.waNome = ""; disegna() })
        box.addView(riga)
        box.addView(testo("Messaggio (anche con emoji)", 13f, alpha = 0.8f))
        box.addView(campo(prefs.waTesto, "Buongiorno 😘", InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES) { prefs.waTesto = it })
        box.addView(testo("Ogni volta che disattivi Notte si apre WhatsApp con il messaggio già scritto: lo invii tu premendo Invia.", 12f, alpha = 0.7f))
        box.addView(bottone("Prova: apri il messaggio ora") {
            try { startActivity(AttesaSblocco.intentWhatsApp(this)) } catch (e: Exception) { Toast.makeText(this, "WhatsApp non trovato", Toast.LENGTH_LONG).show() }
        })
        col.addView(box)
    }

    @Deprecated("API semplice e sufficiente qui")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        val uri = data?.data
        if (requestCode != 77 || resultCode != RESULT_OK || uri == null) return
        // la rubrica dà accesso solo al contatto scelto: non serve il permesso di leggere tutti i contatti
        try {
            contentResolver.query(uri, arrayOf(
                android.provider.ContactsContract.CommonDataKinds.Phone.NUMBER,
                android.provider.ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) { prefs.waNumero = c.getString(0) ?: ""; prefs.waNome = c.getString(1) ?: "" }
            }
        } catch (e: Exception) { Toast.makeText(this, "Non riesco a leggere il contatto", Toast.LENGTH_LONG).show() }
        disegna()
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        disegna()
    }
}
