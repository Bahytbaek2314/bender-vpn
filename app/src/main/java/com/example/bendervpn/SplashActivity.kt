package com.example.bendervpn

import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.widget.ProgressBar
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity

class SplashActivity : AppCompatActivity() {
    private val handler = Handler(Looper.getMainLooper())
    private var step = 0
    private val tick = object : Runnable {
        override fun run() {
            step += 4
            if (step > 100) step = 100
            findViewById<ProgressBar>(R.id.splashBar).progress = step
            findViewById<TextView>(R.id.splashLabel).text = "Загрузка $step%"
            if (step >= 100) {
                startActivity(Intent(this@SplashActivity, MainActivity::class.java))
                finish()
                overridePendingTransition(android.R.anim.fade_in, android.R.anim.fade_out)
            } else {
                handler.postDelayed(this, 70)
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        if (Build.VERSION.SDK_INT >= 31) {
            splashScreen.setOnExitAnimationListener { view -> view.remove() }
        }
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_splash)
        window.statusBarColor = 0xFF0B0B0F.toInt()
        window.navigationBarColor = 0xFF0B0B0F.toInt()
        handler.post(tick)
    }

    override fun onDestroy() {
        handler.removeCallbacks(tick)
        super.onDestroy()
    }
}
