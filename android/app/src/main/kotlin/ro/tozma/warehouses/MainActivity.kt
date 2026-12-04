package ro.tozma.warehouses

import android.app.Activity
import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.nio.charset.StandardCharsets
import java.util.concurrent.Executors

private const val DIRECTORY_URL =
    "https://raw.githubusercontent.com/Danielzapirtan/tozma/main/data/warehouses.json"
private const val PREFS_NAME = "warehouse_directory"
private const val CACHE_KEY = "directory_json"

private data class Warehouse(
    val name: String,
    val address: String,
    val area: String,
    val description: String,
    val mapUrl: String,
    val verified: Boolean,
)

private data class Directory(
    val updatedAt: String,
    val warehouses: List<Warehouse>,
)

class MainActivity : Activity() {
    private val worker = Executors.newSingleThreadExecutor()
    private lateinit var content: LinearLayout
    private lateinit var status: TextView
    private lateinit var progress: ProgressBar
    private lateinit var refreshButton: Button

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = Color.rgb(245, 247, 244)
        window.navigationBarColor = Color.rgb(245, 247, 244)
        window.decorView.systemUiVisibility =
            View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR or View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR
        val screen = createScreen()
        screen.setOnApplyWindowInsetsListener { view, insets ->
            val (top, bottom) = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                val systemBars = insets.getInsets(android.view.WindowInsets.Type.systemBars())
                systemBars.top to systemBars.bottom
            } else {
                @Suppress("DEPRECATION")
                val legacyTop = insets.systemWindowInsetTop
                @Suppress("DEPRECATION")
                val legacyBottom = insets.systemWindowInsetBottom
                legacyTop to legacyBottom
            }
            view.setPadding(view.paddingLeft, top, view.paddingRight, bottom)
            insets
        }
        setContentView(screen)
        refreshDirectory()
    }

    override fun onDestroy() {
        worker.shutdownNow()
        super.onDestroy()
    }

    private fun createScreen(): View {
        val page = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.rgb(245, 247, 244))
        }

        val header = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(22), dp(20), dp(22), dp(14))
        }
        header.addView(text("Ghid local", 13, Color.rgb(23, 107, 85), bold = true))
        header.addView(text("Materiale pentru\ncizmărie", 30, Color.rgb(25, 39, 34), bold = true).apply {
            setPadding(0, dp(5), 0, dp(4))
        })
        header.addView(
            text(
                "Depozite și furnizori în București și împrejurimi",
                15,
                Color.rgb(91, 105, 98),
            ),
        )
        page.addView(header)

        val toolbar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(22), dp(4), dp(22), dp(12))
        }
        status = text("Se încarcă lista…", 13, Color.rgb(91, 105, 98)).apply {
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        progress = ProgressBar(this).apply {
            isIndeterminate = true
            visibility = View.GONE
        }
        refreshButton = Button(this).apply {
            text = "Reîncarcă"
            isAllCaps = false
            setTextColor(Color.rgb(23, 107, 85))
            backgroundTintList = ColorStateList.valueOf(Color.rgb(225, 238, 230))
            setOnClickListener { refreshDirectory() }
        }
        toolbar.addView(status)
        toolbar.addView(progress, LinearLayout.LayoutParams(dp(24), dp(24)).apply {
            marginEnd = dp(8)
        })
        toolbar.addView(refreshButton)
        page.addView(toolbar)

        val scroll = ScrollView(this).apply {
            clipToPadding = false
            setPadding(dp(18), 0, dp(18), dp(20))
        }
        content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }
        scroll.addView(content)
        page.addView(scroll, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            0,
            1f,
        ))
        return page
    }

    private fun refreshDirectory() {
        setLoading(true)
        worker.execute {
            try {
                val json = downloadDirectory()
                val directory = parseDirectory(json)
                getSharedPreferences(PREFS_NAME, MODE_PRIVATE)
                    .edit()
                    .putString(CACHE_KEY, json)
                    .apply()
                runOnUiThread {
                    if (!isFinishing) showDirectory(directory, fromCache = false, warning = null)
                }
            } catch (error: Exception) {
                val cachedJson = getSharedPreferences(PREFS_NAME, MODE_PRIVATE)
                    .getString(CACHE_KEY, null)
                val cachedDirectory = try {
                    cachedJson?.let(::parseDirectory)
                } catch (_: Exception) {
                    null
                }
                runOnUiThread {
                    if (isFinishing) return@runOnUiThread
                    if (cachedDirectory != null) {
                        showDirectory(
                            cachedDirectory,
                            fromCache = true,
                            warning = "Nu s-a putut actualiza lista (${error.message ?: "eroare de rețea"}). Sunt afișate datele salvate.",
                        )
                    } else {
                        setLoading(false)
                        status.text = "Lista nu a putut fi încărcată."
                        showMessage(
                            "Verifică conexiunea la internet și încearcă din nou. Detalii: ${error.message ?: "eroare necunoscută"}",
                        )
                    }
                }
            }
        }
    }

    private fun downloadDirectory(): String {
        val url = URL("$DIRECTORY_URL?refresh=${System.currentTimeMillis()}")
        val connection = (url.openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 12_000
            readTimeout = 15_000
            setRequestProperty("Accept", "application/json")
            setRequestProperty("Cache-Control", "no-cache")
            setRequestProperty("User-Agent", "TozmaAndroid/1.0")
        }
        try {
            val responseCode = connection.responseCode
            if (responseCode !in 200..299) {
                throw IllegalStateException("GitHub a răspuns cu HTTP $responseCode")
            }
            return connection.inputStream
                .bufferedReader(StandardCharsets.UTF_8)
                .use { it.readText() }
        } finally {
            connection.disconnect()
        }
    }

    private fun parseDirectory(json: String): Directory {
        val root = JSONObject(json)
        require(root.getInt("schema_version") == 1) { "Versiune de catalog necunoscută." }
        val items = root.getJSONArray("warehouses")
        val warehouses = (0 until items.length()).map { index ->
            val item = items.getJSONObject(index)
            val mapUrl = item.getString("map_url")
            require(mapUrl.startsWith("https://")) { "Linkul de hartă trebuie să folosească HTTPS." }
            Warehouse(
                name = item.getString("name").requiredText("nume"),
                address = item.getString("address").requiredText("adresă"),
                area = item.getString("area").requiredText("localitate"),
                description = item.getString("description").requiredText("descriere"),
                mapUrl = mapUrl,
                verified = item.optBoolean("verified", false),
            )
        }
        return Directory(
            updatedAt = root.getString("updated_at").requiredText("data actualizării"),
            warehouses = warehouses,
        )
    }

    private fun String.requiredText(field: String): String =
        trim().also { require(it.isNotEmpty()) { "Lipsește câmpul: $field." } }

    private fun showDirectory(directory: Directory, fromCache: Boolean, warning: String?) {
        setLoading(false)
        content.removeAllViews()
        status.text = if (fromCache) {
            "Date salvate · actualizate ${directory.updatedAt}"
        } else {
            "Actualizat ${directory.updatedAt} · ${directory.warehouses.size} locații"
        }
        warning?.let { addNotice(it, error = true) }
        addNotice(
            "Lista de pornire conține căutări orientative, nu adrese confirmate. Verifică informațiile înainte de deplasare și actualizează data/warehouses.json cu furnizori reali.",
            error = false,
        )
        if (directory.warehouses.isEmpty()) {
            showMessage("Nu sunt încă locații în listă. Adaugă furnizori în fișierul JSON din repository.")
            return
        }
        directory.warehouses.forEach(::addWarehouseCard)
        content.addView(
            text(
                "Lista este administrată în fișierul data/warehouses.json din repository.",
                12,
                Color.rgb(104, 116, 109),
            ).apply {
                setPadding(dp(5), dp(12), dp(5), dp(16))
            },
        )
    }

    private fun addWarehouseCard(warehouse: Warehouse) {
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(17), dp(16), dp(17), dp(16))
            background = roundedBackground(Color.WHITE, dp(18))
        }
        val badge = if (warehouse.verified) "VERIFICAT" else "DE VERIFICAT"
        card.addView(text(badge, 11, if (warehouse.verified) Color.rgb(23, 107, 85) else Color.rgb(162, 94, 24), bold = true))
        card.addView(text(warehouse.name, 19, Color.rgb(25, 39, 34), bold = true).apply {
            setPadding(0, dp(7), 0, dp(5))
        })
        card.addView(text("${warehouse.address} · ${warehouse.area}", 14, Color.rgb(76, 91, 83)))
        card.addView(text(warehouse.description, 14, Color.rgb(76, 91, 83)).apply {
            setPadding(0, dp(9), 0, dp(12))
        })
        val mapButton = Button(this).apply {
            text = "Deschide în Google Maps"
            isAllCaps = false
            setTextColor(Color.WHITE)
            backgroundTintList = ColorStateList.valueOf(Color.rgb(23, 107, 85))
            setOnClickListener { openMap(warehouse.mapUrl) }
        }
        card.addView(mapButton)
        content.addView(card, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT,
        ).apply {
            bottomMargin = dp(12)
        })
    }

    private fun openMap(mapUrl: String) {
        try {
            startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(mapUrl)))
        } catch (_: android.content.ActivityNotFoundException) {
            Toast.makeText(this, "Nu există o aplicație disponibilă pentru deschiderea hărții.", Toast.LENGTH_LONG).show()
        }
    }

    private fun addNotice(message: String, error: Boolean) {
        val color = if (error) Color.rgb(255, 239, 230) else Color.rgb(232, 241, 234)
        val ink = if (error) Color.rgb(132, 66, 31) else Color.rgb(59, 83, 68)
        content.addView(text(message, 13, ink).apply {
            setPadding(dp(14), dp(13), dp(14), dp(13))
            background = roundedBackground(color, dp(14))
        }, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT,
        ).apply {
            bottomMargin = dp(12)
        })
    }

    private fun showMessage(message: String) {
        content.removeAllViews()
        content.addView(text(message, 15, Color.rgb(76, 91, 83)).apply {
            setPadding(dp(6), dp(12), dp(6), dp(20))
        })
    }

    private fun setLoading(loading: Boolean) {
        progress.visibility = if (loading) View.VISIBLE else View.GONE
        refreshButton.isEnabled = !loading
        if (loading) status.text = "Se actualizează lista…"
    }

    private fun text(value: String, sizeSp: Int, color: Int, bold: Boolean = false) =
        TextView(this).apply {
            text = value
            textSize = sizeSp.toFloat()
            setTextColor(color)
            if (bold) setTypeface(typeface, Typeface.BOLD)
            setLineSpacing(dp(2).toFloat(), 1f)
        }

    private fun roundedBackground(color: Int, radius: Int) = GradientDrawable().apply {
        setColor(color)
        cornerRadius = radius.toFloat()
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()
}
