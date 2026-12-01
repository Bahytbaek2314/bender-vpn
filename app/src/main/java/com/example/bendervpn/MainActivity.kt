package com.example.bendervpn

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.drawable.GradientDrawable
import android.net.ConnectivityManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.View
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.app.NotificationCompat

class MainActivity : AppCompatActivity() {

    private val vpnPermit = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode == RESULT_OK) {
            startTunnel()
        } else {
            state = 0
            paint()
            Toast.makeText(this, "Без разрешения VPN не включится", Toast.LENGTH_LONG).show()
        }
    }

    private lateinit var vpnButton: PowerButton
    private lateinit var statusText: TextView
    private lateinit var serverText: TextView
    private lateinit var cityText: TextView
    private lateinit var pingText: TextView
    private lateinit var signalBars: SignalBars
    private lateinit var homeFlag: FlagView
    private lateinit var locationsBox: LinearLayout
    private lateinit var proBadge: TextView
    private lateinit var keyTimeRow: LinearLayout
    private lateinit var homePro: TextView
    private lateinit var proState: TextView
    private lateinit var proTime: TextView
    private lateinit var proKeyRow: LinearLayout
    private lateinit var proKeyName: TextView
    private lateinit var proCard: LinearLayout
    private lateinit var proKeyInput: EditText
    private lateinit var saveProKey: TextView
    private lateinit var clearProKey: TextView
    private lateinit var pages: List<View>
    private lateinit var icons: List<LineIcon>
    private lateinit var labels: List<TextView>
    private lateinit var bubbles: List<View>
    private lateinit var serverRow: LinearLayout

    private val handler = Handler(Looper.getMainLooper())
    private var connectRunnable: Runnable? = null
    private var state = 0
    private var connectedAt = 0L
    private var untilMs = 0L
    private var leftCheckAt = 0L
    private val prefs by lazy { getSharedPreferences("vpn", MODE_PRIVATE) }
    private val locationPings = mutableListOf<Triple<Int, TextView, SignalBars>>()

    private data class Place(
        val key: String,
        val title: String,
        val city: String,
        val ping: Int,
        val pro: Boolean
    )

    private val places = listOf(
        Place("ALMATY", "Казахстан", "Алматы", 12, true),
        Place("GERMANY", "Германия", "Франкфурт", 23, true),
        Place("FRANCE", "Франция", "Париж", 29, true),
        Place("RUSSIA", "Россия", "Москва", 19, true),
        Place("ENGLAND", "Англия", "Лондон", 41, true),
        Place("NETHERLANDS", "Нидерланды", "Амстердам", 26, true)
    )

    private val tick = object : Runnable {
        override fun run() {
            if (prefs.getBoolean("want_disconnect", false)) {
                prefs.edit().putBoolean("want_disconnect", false).apply()
                disconnect()
            }
            val place = placeOf(prefs.getString("server", "ALMATY"))
            if (!online()) {
                pingText.text = "нет сети"
                pingText.setTextColor(0xFFFF4D4D.toInt())
                signalBars.pingMs = 999
                if (state == 1) {
                    connectRunnable?.let { handler.removeCallbacks(it) }
                    state = 0
                    Toast.makeText(this@MainActivity, "Сервер не отвечает", Toast.LENGTH_SHORT).show()
                    paint()
                }
            } else {
                val live = livePing(place.ping, 0)
                pingText.text = "$live ms"
                pingText.setTextColor(if (live <= 80) 0xFF3DDC84.toInt() else 0xFFFF4D4D.toInt())
                signalBars.pingMs = live
                prefs.edit().putString("ping", "$live ms").apply()
            }
            locationPings.forEachIndexed { index, item ->
                val live = livePing(item.first, index + 1)
                item.second.text = if (online()) "$live ms" else "нет сети"
                item.second.setTextColor(if (!online() || live > 80) 0xFFFF4D4D.toInt() else 0xFF3DDC84.toInt())
                item.third.pingMs = if (online()) live else 999
            }
            if (state == 2) {
                val seconds = ((System.currentTimeMillis() - connectedAt) / 1000L).toInt().coerceAtLeast(0)
                statusText.text = "Подключено · ${clock(seconds)}"
                statusText.setTextColor(0xFF3DDC84.toInt())
                notifyConnected(place.title, clock(seconds))
            }
            val code = prefs.getString("wg_key", "")?.trim().orEmpty()
            val short = code.startsWith("key") && code.length in 11..13
            if (short && untilMs > 0L) {
                val left = ((untilMs - System.currentTimeMillis()) / 1000L).toInt()
                showLeft(left)
            }
            if (short && System.currentTimeMillis() - leftCheckAt > 30000L) {
                leftCheckAt = System.currentTimeMillis()
                askLeft()
            }
            handler.postDelayed(this, 1000)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
        vpnButton = findViewById(R.id.vpnButton)
        statusText = findViewById(R.id.statusText)
        serverText = findViewById(R.id.serverText)
        cityText = findViewById(R.id.cityText)
        pingText = findViewById(R.id.pingText)
        signalBars = findViewById(R.id.signalBars)
        homeFlag = findViewById(R.id.homeFlag)
        locationsBox = findViewById(R.id.locationsBox)
        proBadge = findViewById(R.id.proBadge)
        keyTimeRow = findViewById(R.id.keyTimeRow)
        homePro = findViewById(R.id.homePro)
        proState = findViewById(R.id.proState)
        proTime = findViewById(R.id.proTime)
        proKeyRow = findViewById(R.id.proKeyRow)
        proKeyName = findViewById(R.id.proKeyName)
        proCard = findViewById(R.id.proCard)
        proKeyInput = findViewById(R.id.proKeyInput)
        saveProKey = findViewById(R.id.saveProKey)
        clearProKey = findViewById(R.id.clearProKey)
        pages = listOf(
            findViewById(R.id.homePage),
            findViewById(R.id.proPage),
            findViewById(R.id.locationsPage),
            findViewById(R.id.settingsPage)
        )
        icons = listOf(
            findViewById(R.id.iconHome),
            findViewById(R.id.iconPro),
            findViewById(R.id.iconLocations),
            findViewById(R.id.iconSettings)
        )
        labels = listOf(
            findViewById(R.id.labelHome),
            findViewById(R.id.labelPro),
            findViewById(R.id.labelLocations),
            findViewById(R.id.labelSettings)
        )
        bubbles = listOf(
            findViewById(R.id.bubbleHome),
            findViewById(R.id.bubblePro),
            findViewById(R.id.bubbleLocations),
            findViewById(R.id.bubbleSettings)
        )

        val density = resources.displayMetrics.density
        serverRow = findViewById(R.id.serverRow)
        serverRow.background = round(0xFF161616.toInt(), 22f * density, 0xFF3A3050.toInt())
        serverRow.setOnClickListener { showPage(2) }
        findViewById<LinearLayout>(R.id.bottomBar).background = round(0xFF141414.toInt(), 28f * density)

        proCard.background = round(0xFF161616.toInt(), 18f * density)
        proKeyRow.background = round(0xFF161616.toInt(), 16f * density, 0xFF3A3050.toInt())
        findViewById<LineIcon>(R.id.proKeyIcon).accent = true
        proKeyInput.background = round(0xFF161616.toInt(), 16f * density, 0xFF3A3050.toInt())
        saveProKey.background = round(0xFFB388FF.toInt(), 16f * density)
        homePro.background = round(0xFF2A2040.toInt(), 20f * density)
        saveProKey.setOnClickListener { saveKey() }
        clearProKey.setOnClickListener { clearKey() }
        listOf(R.id.rowSupport, R.id.rowTelegram).forEach { id ->
            findViewById<LinearLayout>(id).background = round(0xFF161616.toInt(), 16f * density)
        }
        findViewById<View>(R.id.rowSupport).setOnClickListener {
            openInfo("Поддержка", "Ключ Premium приходит из Telegram-бота. Если не пришёл, напиши туда же.")
        }
        findViewById<View>(R.id.rowTelegram).setOnClickListener {
            openInfo("Наш Telegram", "Бот присылает ключ Premium. Его нужно вставить во вкладке Premium.")
        }
        listOf(R.id.tabHome, R.id.tabPro, R.id.tabLocations, R.id.tabSettings)
            .forEachIndexed { index, id ->
                findViewById<View>(id).setOnClickListener { showPage(index) }
            }

        if (!prefs.getBoolean("almaty_default", false)) {
            prefs.edit().putString("server", "ALMATY").putString("ping", "12 ms").putBoolean("almaty_default", true).apply()
        }
        showServer()
        refreshPro()
        paint()
        vpnButton.setOnClickListener { onPower() }
        showPage(0)
        handler.post(tick)
    }

    override fun onResume() {
        super.onResume()
        showServer()
        refreshPro()
        if (pages[2].visibility == View.VISIBLE) fillLocations()
    }

    private fun round(color: Int, radius: Float, stroke: Int = 0): GradientDrawable {
        val shape = GradientDrawable()
        shape.setColor(color)
        shape.cornerRadius = radius
        if (stroke != 0) {
            val width = (resources.displayMetrics.density * 1.2f).toInt().coerceAtLeast(1)
            shape.setStroke(width, stroke)
        }
        return shape
    }

    private fun loggedIn() = prefs.getBoolean("logged_in", false)

    private fun deviceId(): String {
        return android.provider.Settings.Secure.getString(contentResolver, android.provider.Settings.Secure.ANDROID_ID) ?: "android"
    }

    private fun askLeft() {
        val code = prefs.getString("wg_key", "")?.trim().orEmpty()
        if (!(code.startsWith("key") && code.length in 11..13)) return
        Thread {
            try {
                val url = java.net.URL("http://195.210.47.36:8787/check?key=" + java.net.URLEncoder.encode(code, "UTF-8") + "&device=" + java.net.URLEncoder.encode(deviceId(), "UTF-8"))
                val text = url.openStream().bufferedReader().use { it.readText() }
                if (!text.contains("\"ok\":true") && !text.contains("\"ok\": true")) {
                    handler.post {
                        untilMs = 0L
                        prefs.edit().remove("wg_key").apply()
                        refreshPro()
                        Toast.makeText(this, "Ключ не принят", Toast.LENGTH_SHORT).show()
                    }
                    return@Thread
                }
                val at = text.indexOf("seconds_left")
                if (at < 0) return@Thread
                val digits = text.substring(at).dropWhile { !it.isDigit() }.takeWhile { it.isDigit() }
                val seconds = digits.toLongOrNull() ?: return@Thread
                untilMs = System.currentTimeMillis() + seconds * 1000L
                handler.post {
                    showLeft(seconds.toInt())
                }
            } catch (_: Exception) {
            }
        }.start()
    }

    private fun hasPro() = !prefs.getString("wg_key", "").isNullOrBlank()

    private fun online(): Boolean {
        val cm = getSystemService(ConnectivityManager::class.java) ?: return false
        return cm.activeNetwork != null
    }

    private fun livePing(base: Int, salt: Int): Int {
        val wave = ((System.currentTimeMillis() / 1000L) + salt) % 5
        return (base + wave - 2).toInt().coerceAtLeast(8)
    }

    private fun word(n: Int, one: String, few: String, many: String): String {
        val n100 = kotlin.math.abs(n) % 100
        val n10 = n100 % 10
        val w = if (n100 in 11..14) many else if (n10 == 1) one else if (n10 in 2..4) few else many
        return "$n $w"
    }

    private fun leftText(total: Int): String {
        val t = total.coerceAtLeast(0)
        val d = t / 86400
        val h = (t % 86400) / 3600
        val m = (t % 3600) / 60
        val parts = ArrayList<String>()
        if (d > 0) parts.add(word(d, "день", "дня", "дней"))
        if (h > 0) parts.add(word(h, "час", "часа", "часов"))
        if (m > 0 || parts.isEmpty()) parts.add(word(m, "минута", "минуты", "минут"))
        return parts.joinToString(" ")
    }

    private fun showLeft(seconds: Int) {
        keyTimeRow.visibility = View.VISIBLE
        if (seconds <= 0) {
            proBadge.text = "ключ кончился"
            proBadge.setTextColor(0xFFFF5A5A.toInt())
        } else {
            proBadge.text = leftText(seconds)
            val color = if (seconds < 3600) 0xFFFF5A5A.toInt() else if (seconds < 86400) 0xFFFFB020.toInt() else 0xFFD0D0D0.toInt()
            proBadge.setTextColor(color)
        }
        paintPro()
    }

    private fun paintPro() {
        val key = prefs.getString("wg_key", "")?.trim().orEmpty()
        if (key.isEmpty()) {
            proState.text = "Ключа нет"
            proState.setTextColor(0xFFAAAAAA.toInt())
            proKeyRow.visibility = View.GONE
            proCard.visibility = View.VISIBLE
            proKeyInput.visibility = View.VISIBLE
            saveProKey.visibility = View.VISIBLE
            clearProKey.visibility = View.GONE
            return
        }
        proKeyName.text = key
        proKeyRow.visibility = View.VISIBLE
        proCard.visibility = View.GONE
        proKeyInput.visibility = View.GONE
        saveProKey.visibility = View.GONE
        clearProKey.visibility = View.VISIBLE
        val known = untilMs > 0L
        val left = if (known) ((untilMs - System.currentTimeMillis()) / 1000L).toInt() else 1
        val alive = left > 0
        if (!alive) {
            proState.text = "Ключ кончился"
            proState.setTextColor(0xFFFF5A5A.toInt())
            proTime.text = "ключ кончился"
            proTime.setTextColor(0xFFFF5A5A.toInt())
        } else if (known) {
            proState.text = "Ключ активен"
            proState.setTextColor(0xFF3DDC84.toInt())
            proTime.text = leftText(left)
            val color = if (left < 3600) 0xFFFF5A5A.toInt() else if (left < 86400) 0xFFFFB020.toInt() else 0xFFD0D0D0.toInt()
            proTime.setTextColor(color)
        } else {
            proState.text = "Ключ активен"
            proState.setTextColor(0xFF3DDC84.toInt())
            proTime.text = ""
        }
    }

    private fun clock(total: Int): String {
        val h = total / 3600
        val m = (total % 3600) / 60
        val s = total % 60
        return "%02d:%02d:%02d".format(h, m, s)
    }

    private fun blockPremium() {
        AlertDialog.Builder(this)
            .setTitle("Premium")
            .setMessage("Нужен ключ Premium")
            .setNegativeButton("Закрыть", null)
            .setPositiveButton("Подписка") { _, _ -> showPage(1) }
            .show()
    }

    private fun refreshPro() {
        val on = hasPro()
        if (!on) keyTimeRow.visibility = View.GONE
        paintPro()
        val saved = prefs.getString("wg_key", "") ?: ""
        if (proKeyInput.text.toString() != saved) proKeyInput.setText(saved)
        askLeft()
    }

    private fun saveKey() {
        val key = proKeyInput.text.toString().trim()
        if (key.isEmpty()) {
            Toast.makeText(this, "Вставь ключ", Toast.LENGTH_SHORT).show()
            return
        }
        Toast.makeText(this, "Проверяю ключ...", Toast.LENGTH_SHORT).show()
        Thread {
            try {
                val url = java.net.URL("http://195.210.47.36:8787/check?key=" + java.net.URLEncoder.encode(key, "UTF-8") + "&device=" + java.net.URLEncoder.encode(deviceId(), "UTF-8"))
                val text = url.openStream().bufferedReader().use { it.readText() }
                val ok = text.contains("\"ok\":true") || text.contains("\"ok\": true")
                val errAt = text.indexOf("\"error\"")
                val err = if (errAt >= 0) {
                    text.substring(errAt).substringAfter(":").substringAfter("\"").substringBefore("\"")
                } else "Ключ не найден"
                handler.post {
                    if (!ok) {
                        Toast.makeText(this, err, Toast.LENGTH_LONG).show()
                        return@post
                    }
                    untilMs = 0L
                    prefs.edit().putString("wg_key", key).apply()
                    Toast.makeText(this, "Premium включён. Доступны все серверы.", Toast.LENGTH_SHORT).show()
                    refreshPro()
                }
            } catch (_: Exception) {
                handler.post {
                    Toast.makeText(this, "Сервер ключей не ответил", Toast.LENGTH_LONG).show()
                }
            }
        }.start()
    }

    private fun clearKey() {
        val current = placeOf(prefs.getString("server", "ALMATY"))
        untilMs = 0L
        val edit = prefs.edit().remove("wg_key")
        if (current.pro) {
            edit.putString("server", "ALMATY").putString("ping", "12 ms")
            disconnect()
        }
        edit.apply()
        proKeyInput.setText("")
        showServer()
        refreshPro()
        Toast.makeText(this, "Ключ удалён", Toast.LENGTH_SHORT).show()
    }

    private fun showPage(index: Int) {
        pages.forEachIndexed { i, view ->
            view.visibility = if (i == index) View.VISIBLE else View.GONE
        }
        val purple = 0xFFB388FF.toInt()
        val gray = 0xFF8E8E8E.toInt()
        icons.forEachIndexed { i, icon -> icon.accent = i == index }
        labels.forEachIndexed { i, label ->
            label.setTextColor(if (i == index) purple else gray)
        }
        bubbles.forEachIndexed { i, bubble ->
            bubble.background = if (i == index) round(0xFF2A2040.toInt(), 100f) else null
        }
        if (index == 2) fillLocations()
    }

    private fun fillLocations() {
        locationsBox.removeAllViews()
        locationPings.clear()
        val density = resources.displayMetrics.density
        fun dp(v: Int) = (v * density).toInt()
        val selected = prefs.getString("server", "ALMATY")
        places.forEach { place ->
            val chosen = place.key == selected
            val row = LinearLayout(this)
            row.orientation = LinearLayout.HORIZONTAL
            row.gravity = Gravity.CENTER_VERTICAL
            row.setPadding(dp(14), dp(14), dp(14), dp(14))
            row.background = round(if (chosen) 0xFF1C1428.toInt() else 0xFF161616.toInt(), 16f * density)
            val params = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
            params.bottomMargin = dp(10)
            row.layoutParams = params

            val flag = FlagView(this)
            flag.code = codeOf(place.key)
            flag.chosen = chosen
            val flagParams = LinearLayout.LayoutParams(dp(40), dp(28))
            flagParams.marginEnd = dp(12)
            flag.layoutParams = flagParams

            val texts = LinearLayout(this)
            texts.orientation = LinearLayout.VERTICAL
            texts.layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            val title = TextView(this)
            title.text = place.title
            title.textSize = 16f
            title.setTextColor(if (chosen) 0xFFB388FF.toInt() else 0xFFFFFFFF.toInt())
            val city = TextView(this)
            city.text = place.city
            city.textSize = 13f
            city.setTextColor(0xFF8E8E8E.toInt())
            texts.addView(title)
            texts.addView(city)
            row.addView(flag)
            row.addView(texts)

            val unlocked = hasPro()
            val crown = LineIcon(this)
            crown.tag = "crown"
            crown.accent = true
            val crownParams = LinearLayout.LayoutParams(dp(22), dp(22))
            crownParams.marginEnd = dp(8)
            crown.layoutParams = crownParams
            row.addView(crown)
            val pingView = TextView(this)
            pingView.text = "${place.ping} ms"
            pingView.textSize = 14f
            pingView.setTextColor(0xFF3DDC84.toInt())
            row.addView(pingView)
            val bars = SignalBars(this)
            bars.pingMs = place.ping
            val barsParams = LinearLayout.LayoutParams(dp(28), dp(16))
            barsParams.marginStart = dp(8)
            bars.layoutParams = barsParams
            row.addView(bars)
            locationPings.add(Triple(place.ping, pingView, bars))
            if (chosen) {
                val mark = TextView(this)
                mark.text = "✓"
                mark.textSize = 18f
                mark.setTextColor(0xFFB388FF.toInt())
                val markParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                )
                markParams.marginStart = dp(10)
                mark.layoutParams = markParams
                row.addView(mark)
            }

            row.setOnClickListener {
                if (!unlocked) {
                    blockPremium()
                } else {
                    prefs.edit().putString("server", place.key).putString("ping", "${place.ping} ms").apply()
                    connectRunnable?.let { handler.removeCallbacks(it) }
                    if (state != 0) disconnect()
                    showServer()
                    paint()
                    showPage(0)
                }
            }
            locationsBox.addView(row)
        }
    }

    private fun codeOf(name: String) = when (name) {
        "FRANCE" -> "FR"
        "ENGLAND" -> "GB"
        "NETHERLANDS" -> "NL"
        "RUSSIA" -> "RU"
        "ALMATY" -> "KZ"
        else -> "DE"
    }

    private fun placeOf(name: String?) = places.firstOrNull { it.key == name } ?: places[0]

    private fun showServer() {
        val place = placeOf(prefs.getString("server", "ALMATY"))
        serverText.text = place.title
        cityText.text = place.city
        homeFlag.code = codeOf(place.key)
        homeFlag.invalidate()
        homePro.visibility = View.GONE
        if (!online()) {
            pingText.text = "нет сети"
            pingText.setTextColor(0xFFFF4D4D.toInt())
            return
        }
        val live = livePing(place.ping, 0)
        pingText.text = "$live ms"
        signalBars.pingMs = live
        pingText.setTextColor(if (live <= 80) 0xFF3DDC84.toInt() else 0xFFFF4D4D.toInt())
    }

    private fun onPower() {
        if (state != 0) {
            disconnect()
            return
        }
        if (!online()) {
            Toast.makeText(this, "Нет интернета", Toast.LENGTH_LONG).show()
            return
        }
        val place = placeOf(prefs.getString("server", "ALMATY"))
        if (place.pro && !hasPro()) {
            blockPremium()
            return
        }
        if (place.key != "ALMATY") {
            prefs.edit().putString("server", "ALMATY").putString("ping", "12 ms").apply()
            showServer()
            Toast.makeText(this, "Пока работает только Алматы", Toast.LENGTH_LONG).show()
        }
        state = 1
        paint()
        val permit = android.net.VpnService.prepare(this)
        if (permit != null) {
            Toast.makeText(this, "Разреши VPN", Toast.LENGTH_SHORT).show()
            vpnPermit.launch(permit)
            return
        }
        startTunnel()
    }

    private fun startTunnel() {
        state = 1
        paint()
        Toast.makeText(this, "Подключаю Алматы", Toast.LENGTH_SHORT).show()
        val started = magga(true, done = { ok ->
            if (!ok) {
                state = 0
                paint()
                return@magga
            }
            state = 2
            connectedAt = System.currentTimeMillis()
            paint()
            askNotify()
        })
        if (!started) {
            state = 0
            paint()
        }
    }

    private fun disconnect() {
        connectRunnable?.let { handler.removeCallbacks(it) }
        if (state != 0) magga(false)
        state = 0
        connectedAt = 0L
        hideNotification()
        paint()
    }

    private fun paint() {
        val label: String
        val color: Int
        if (state == 2) {
            vpnButton.setMode(2)
            val seconds = ((System.currentTimeMillis() - connectedAt) / 1000L).toInt().coerceAtLeast(0)
            label = "Подключено · ${clock(seconds)}"
            color = 0xFF3DDC84.toInt()
        } else if (state == 1) {
            vpnButton.setMode(1)
            label = "Подключение..."
            color = 0xFFFF9A3C.toInt()
        } else {
            vpnButton.setMode(0)
            label = "Нажми для подключения"
            color = 0xFFAAAAAA.toInt()
        }
        statusText.text = label
        statusText.setTextColor(color)
        val density = resources.displayMetrics.density
        if (state == 2) {
            serverRow.background = round(0xFF1C1428.toInt(), 22f * density, 0xFFB388FF.toInt())
        } else {
            serverRow.background = round(0xFF161616.toInt(), 22f * density, 0xFF3A3050.toInt())
        }
        prefs.edit().putString("link_state", label).apply()
    }

    private fun askNotify() {
        if (Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 41)
        }
    }

    private fun notifyConnected(country: String, time: String) {
        if (Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            return
        }
        val nm = getSystemService(NotificationManager::class.java)
        if (Build.VERSION.SDK_INT >= 26) {
            nm.createNotificationChannel(
                NotificationChannel("magga", "MAGGA", NotificationManager.IMPORTANCE_LOW)
            )
        }
        val off = PendingIntent.getBroadcast(
            this,
            1,
            Intent(this, MaggaReceiver::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val note = NotificationCompat.Builder(this, "magga")
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("MAGGA подключён")
            .setContentText("$country · $time")
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .addAction(0, "Отключить", off)
            .build()
        nm.notify(41, note)
    }

    private fun hideNotification() {
        getSystemService(NotificationManager::class.java).cancel(41)
    }

    private fun openInfo(title: String, body: String) {
        startActivity(
            Intent(this, InfoActivity::class.java)
                .putExtra("title", title)
                .putExtra("body", body)
        )
    }

    override fun onDestroy() {
        connectRunnable?.let { handler.removeCallbacks(it) }
        handler.removeCallbacks(tick)
        super.onDestroy()
    }
}
