package pt.jindungo.radio

import android.app.Activity
import android.os.Bundle
import android.graphics.Color
import android.view.Gravity
import android.widget.*

class MainActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val prefs = getSharedPreferences("radio", MODE_PRIVATE)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(32, 32, 32, 32)
            setBackgroundColor(Color.rgb(12, 12, 14))
        }
        fun label(value: String, size: Float, color: Int = Color.WHITE) =
            TextView(this).apply { text = value; textSize = size; setTextColor(color); gravity = Gravity.CENTER }
        root.addView(label("RADIO JINDUNGO", 32f))
        root.addView(label("CAR EDITION · desenvolvimento", 18f, Color.rgb(255, 90, 75)))
        val artist = EditText(this).apply {
            setSingleLine(true)
            textSize = 24f
            setText(prefs.getString("artist", "@dj_jindungo"))
            hint = "@artista"
            contentDescription = "Artista público"
        }
        root.addView(artist)
        val status = label("Catálogo e reprodução ainda indisponíveis nesta base.", 20f)
        root.addView(Button(this).apply {
            text = "Guardar artista"
            textSize = 20f
            setOnClickListener {
                val handle = artist.text.toString().trim().removePrefix("@")
                if (!handle.matches(Regex("[A-Za-z0-9_.-]{1,64}"))) {
                    artist.error = "Introduz um nome de artista válido"
                } else {
                    prefs.edit().putString("artist", "@$handle").apply()
                    artist.setText("@$handle")
                    status.text = "Artista guardado. Catálogo ainda indisponível."
                }
            }
        })
        root.addView(status)
        setContentView(ScrollView(this).apply { addView(root); isFillViewport = true })
    }
}
