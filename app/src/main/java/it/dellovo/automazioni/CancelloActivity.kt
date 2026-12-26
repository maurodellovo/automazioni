package it.dellovo.automazioni

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.WindowManager
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView

/** Schermata intera (anche a schermo spento e bloccato) con il conto alla rovescia del cancello e un grande Annulla. */
class CancelloActivity : Activity() {
    companion object {
        private fun p(ctx: Context) = ctx.getSharedPreferences("luoghi", Context.MODE_PRIVATE)
        fun segna(ctx: Context, quando: Long, motivo: String) =
            p(ctx).edit().putLong("cancelloQuando", quando).putString("cancelloMotivo", motivo).apply()
        fun motivo(ctx: Context) = p(ctx).getString("cancelloMotivo", "") ?: ""
        fun azzera(ctx: Context) = p(ctx).edit().remove("cancelloQuando").apply()
        fun quando(ctx: Context) = p(ctx).getLong("cancelloQuando", 0L)
        fun intent(ctx: Context) = Intent(ctx, CancelloActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_NO_USER_ACTION)
    }

    private val h = Handler(Looper.getMainLooper())
    private lateinit var conto: TextView

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        if (android.os.Build.VERSION.SDK_INT >= 27) { setShowWhenLocked(true); setTurnScreenOn(true) }
        @Suppress("DEPRECATION")
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON or WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
            WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON)
        val d = resources.displayMetrics.density
        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER
            setBackgroundColor(Color.parseColor("#14171C")); setPadding((24 * d).toInt(), 0, (24 * d).toInt(), 0)
        }
        col.addView(TextView(this).apply {
            text = motivo(this@CancelloActivity); textSize = 30f; setTextColor(Color.WHITE); typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER; setPadding(0, 0, 0, (20 * d).toInt())
            visibility = if (text.isEmpty()) android.view.View.GONE else android.view.View.VISIBLE
        })
        col.addView(android.widget.ImageView(this).apply {
            setImageResource(R.drawable.ic_cancello); setColorFilter(Color.parseColor("#F2B705"))
            layoutParams = LinearLayout.LayoutParams((110 * d).toInt(), (110 * d).toInt()).apply { gravity = Gravity.CENTER_HORIZONTAL; bottomMargin = (12 * d).toInt() }
        })
        col.addView(TextView(this).apply {
            text = "Il cancello si attiva tra"; textSize = 22f; setTextColor(Color.WHITE); gravity = Gravity.CENTER
        })
        conto = TextView(this).apply { textSize = 96f; setTextColor(Color.parseColor("#F2B705")); typeface = Typeface.DEFAULT_BOLD; gravity = Gravity.CENTER }
        col.addView(conto)
        col.addView(Button(this).apply {
            text = "ANNULLA"; textSize = 32f; setTextColor(Color.WHITE); typeface = Typeface.DEFAULT_BOLD
            background = GradientDrawable().apply { setColor(Color.parseColor("#C62828")); cornerRadius = 28 * d }
            layoutParams = LinearLayout.LayoutParams(-1, (130 * d).toInt()).apply { topMargin = (36 * d).toInt() }
            setOnClickListener {
                HomeAssistant.annulla(this@CancelloActivity)
                Luoghi.scriviUltimo(this@CancelloActivity, Azioni.ora() + " · cancello annullato")
                finish()
            }
        })
        col.addView(TextView(this).apply {
            text = "Se non tocchi nulla, allo scadere il cancello si attiva."; textSize = 15f
            setTextColor(Color.parseColor("#B0B6BF")); gravity = Gravity.CENTER; setPadding(0, (20 * d).toInt(), 0, 0)
        })
        setContentView(col)
        aggiorna()
    }

    private fun aggiorna() {
        val q = quando(this)
        val resto = q - System.currentTimeMillis()
        if (q == 0L || resto <= 0) { finish(); return }   // annullato altrove o già scaduto
        conto.text = ((resto + 999) / 1000).toString()
        h.postDelayed({ aggiorna() }, 250)
    }

    override fun onDestroy() { h.removeCallbacksAndMessages(null); super.onDestroy() }
}
