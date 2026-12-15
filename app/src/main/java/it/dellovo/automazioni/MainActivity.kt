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
import android.widget.LinearLayout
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
    }

    override fun onResume() {
        super.onResume()
        Azioni.programma(this)
        disegna()
    }

    private fun dp(v: Int) = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v.toFloat(), resources.displayMetrics).toInt()

    private fun testo(s: String, size: Float = 15f, bold: Boolean = false, alpha: Float = 1f) = TextView(this).apply {
        text = s; textSize = size; this.alpha = alpha
        if (bold) setTypeface(typeface, Typeface.BOLD)
        setPadding(0, dp(4), 0, dp(4))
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

    @SuppressLint("BatteryLife")
    private fun disegna() {
        val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(20), dp(24), dp(20), dp(32)) }
        col.addView(testo("Automazioni", 24f, true))

        // ---- Permessi
        col.addView(testo("Permessi", 18f, true).apply { setPadding(0, dp(16), 0, dp(4)) })
        permesso(col, "Accesso a Non disturbare", Azioni.haNonDisturbare(this),
            "Serve per togliere il silenzioso e la modalità Non disturbare quando suona la sveglia.") {
            startActivity(Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS))
        }
        if (Build.VERSION.SDK_INT >= 31) permesso(col, "Sveglie e promemoria", Azioni.puoSveglieEsatte(this),
            "Serve per intervenire esattamente all'ora della sveglia.") {
            startActivity(Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:$packageName")))
        }
        if (Build.VERSION.SDK_INT >= 31) permesso(col, "Dispositivi nelle vicinanze (Bluetooth)", btOk(),
            "Serve per riconoscere quando si collega l'auto e per accendere il Bluetooth alla sveglia.") {
            requestPermissions(arrayOf(Manifest.permission.BLUETOOTH_CONNECT), 1)
        }
        permesso(col, "Modifica impostazioni di sistema", Azioni.puoScrivereImpostazioni(this),
            "Serve per attivare la vibrazione insieme alla suoneria.") {
            startActivity(Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, Uri.parse("package:$packageName")))
        }
        permesso(col, "Batteria senza restrizioni", batteriaOk(),
            "Evita che il telefono blocchi l'app quando è in background.") {
            startActivity(Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:$packageName")))
        }
        if (Build.MANUFACTURER.equals("Xiaomi", true) || Build.MANUFACTURER.equals("Redmi", true) || Build.MANUFACTURER.equals("POCO", true)) {
            col.addView(testo("Xiaomi: attiva anche \"Avvio automatico\" per questa app, altrimenti dopo un riavvio non funziona.", 13f, alpha = 0.8f))
            col.addView(bottone("Apri Avvio automatico") {
                val miui = Intent().setComponent(ComponentName("com.miui.securitycenter", "com.miui.permcenter.autostart.AutoStartManagementActivity"))
                try { startActivity(miui) } catch (e: Exception) {
                    startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName")))
                }
            })
        }

        // ---- Regola sveglia
        col.addView(testo("Quando suona la sveglia", 18f, true).apply { setPadding(0, dp(20), 0, dp(4)) })
        col.addView(Switch(this).apply {
            text = "Attiva"; isChecked = prefs.sveglia; setTypeface(typeface, Typeface.BOLD)
            setOnCheckedChangeListener { _, v -> prefs.sveglia = v; Azioni.programma(this@MainActivity); disegna() }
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
        }
        val info = getSystemService(AlarmManager::class.java).nextAlarmClock
        val prossima = info?.triggerTime
        // quale app ha impostato la "prossima sveglia" che vede Android (utile se l'orario non torna)
        val daApp = info?.showIntent?.creatorPackage?.let { pkg ->
            try { packageManager.getApplicationLabel(packageManager.getApplicationInfo(pkg, 0)).toString() } catch (e: Exception) { pkg }
        }
        col.addView(testo(when {
            !prefs.sveglia -> "Disattivata"
            prossima == null -> "Nessuna sveglia impostata nel telefono"
            else -> "Prossima sveglia: ${Azioni.ora(prossima)}${if (daApp != null) " (impostata da: $daApp)" else ""} – interverrò a quell'ora" +
                if (!Azioni.puoSveglieEsatte(this)) " (senza il permesso \"Sveglie e promemoria\" potrei tardare qualche minuto)" else ""
        }, 14f, alpha = 0.8f))
        col.addView(bottone("Prova ora") { Toast.makeText(this, Azioni.suoneriaAlMassimo(this), Toast.LENGTH_LONG).show(); disegna() })

        // ---- Regola auto
        col.addView(testo("Quando si collega l'auto", 18f, true).apply { setPadding(0, dp(20), 0, dp(4)) })
        col.addView(Switch(this).apply {
            text = "Attiva: volume dei media al massimo"; isChecked = prefs.auto; setTypeface(typeface, Typeface.BOLD)
            setOnCheckedChangeListener { _, v -> prefs.auto = v; disegna() }
        })
        if (!prefs.auto) {
            col.addView(testo("Disattivata", 14f, alpha = 0.7f))
        } else if (!btOk()) {
            col.addView(testo("Dai il permesso Bluetooth qui sopra per scegliere l'auto.", 14f, alpha = 0.8f))
        } else {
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
        col.addView(bottone("Prova ora") { Toast.makeText(this, Azioni.mediaAlMassimo(this), Toast.LENGTH_LONG).show(); disegna() })

        if (prefs.ultimo.isNotEmpty()) {
            col.addView(testo("Ultimo intervento", 18f, true).apply { setPadding(0, dp(20), 0, dp(4)) })
            col.addView(testo(prefs.ultimo, 14f, alpha = 0.8f))
        }

        setContentView(ScrollView(this).apply { addView(col) })
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        disegna()
    }
}
