package com.example.wifilimiter

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.VpnService
import android.net.wifi.WifiManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.text.InputType
import android.view.View
import android.widget.*
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat

class MainActivity : AppCompatActivity() {

    private lateinit var prefs: Prefs
    private lateinit var ssidEt: EditText
    private lateinit var limitEt: EditText
    private lateinit var modeGroup: RadioGroup
    private lateinit var status: TextView
    private val handler = Handler(Looper.getMainLooper())

    private val permLauncher =
        registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { askVpn() }
    private val vpnLauncher =
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { startMonitor() }

    private val refresh = object : Runnable {
        override fun run() {
            prefs.rollDay()
            val limit = prefs.limitMb
            val pct = if (limit > 0) (prefs.used * 100 / (limit * 1048576)).coerceAtMost(100) else 0
            status.text = "الاستهلاك اليوم: ${MonitorService.fmt(prefs.used)} / $limit MB  ($pct%)\n" +
                (if (prefs.reached) "⛔ تم الوصول للحد اليومي\n" else "") +
                (if (prefs.enabled) "✅ المراقبة شغالة" else "⏸ المراقبة متوقفة")
            handler.postDelayed(this, 1000)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        prefs = Prefs(this)

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(48, 48, 48, 48)
            layoutDirection = View.LAYOUT_DIRECTION_RTL
        }
        fun label(t: String) = TextView(this).apply { text = t; textSize = 16f; setPadding(0, 24, 0, 4) }

        root.addView(TextView(this).apply { text = "محدد استهلاك الواي فاي"; textSize = 22f })

        root.addView(label("اسم شبكة الواي فاي (SSID)"))
        ssidEt = EditText(this).apply { setText(prefs.ssid); hint = "مثال: Home-WiFi" }
        root.addView(ssidEt)
        root.addView(Button(this).apply {
            text = "استخدم الشبكة المتصل بيها حاليًا"
            setOnClickListener { fillCurrentSsid() }
        })

        root.addView(label("الحد اليومي (ميجابايت)"))
        limitEt = EditText(this).apply {
            inputType = InputType.TYPE_CLASS_NUMBER
            setText(prefs.limitMb.toString())
        }
        root.addView(limitEt)

        root.addView(label("عند الوصول للحد"))
        modeGroup = RadioGroup(this).apply {
            addView(RadioButton(context).apply { id = 100; text = "قطع الإنترنت بالكامل" })
            addView(RadioButton(context).apply { id = 101; text = "تقليل السرعة (تقريبي)" })
            check(if (prefs.mode == 0) 100 else 101)
        }
        root.addView(modeGroup)

        status = TextView(this).apply { textSize = 16f; setPadding(0, 32, 0, 32) }
        root.addView(status)

        root.addView(Button(this).apply { text = "ابدأ المراقبة"; setOnClickListener { onStart() } })
        root.addView(Button(this).apply { text = "أوقف المراقبة"; setOnClickListener { onStop() } })
        root.addView(Button(this).apply {
            text = "صفّر عداد اليوم / ارفع الحظر"
            setOnClickListener { prefs.resetToday() }
        })

        setContentView(ScrollView(this).apply { addView(root) })
    }

    override fun onResume() { super.onResume(); handler.post(refresh) }
    override fun onPause() { super.onPause(); handler.removeCallbacks(refresh) }

    @Suppress("DEPRECATION")
    private fun fillCurrentSsid() {
        if (!hasLocation()) { permLauncher.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION)); return }
        val wm = applicationContext.getSystemService(WIFI_SERVICE) as WifiManager
        val s = wm.connectionInfo?.ssid?.trim('"')
        if (s.isNullOrEmpty() || s == "<unknown ssid>") {
            Toast.makeText(this, "مش قادر أقرأ اسم الشبكة. تأكد إن الـ Location شغال وإنك متصل بواي فاي", Toast.LENGTH_LONG).show()
        } else ssidEt.setText(s)
    }

    private fun hasLocation() = ContextCompat.checkSelfPermission(
        this, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED

    private fun onStart() {
        prefs.ssid = ssidEt.text.toString().trim()
        prefs.limitMb = limitEt.text.toString().toLongOrNull() ?: 1024
        prefs.mode = if (modeGroup.checkedRadioButtonId == 100) 0 else 1
        if (prefs.ssid.isEmpty()) {
            Toast.makeText(this, "اكتب اسم الشبكة الأول", Toast.LENGTH_SHORT).show(); return
        }
        val perms = mutableListOf(Manifest.permission.ACCESS_FINE_LOCATION)
        if (Build.VERSION.SDK_INT >= 33) perms += Manifest.permission.POST_NOTIFICATIONS
        permLauncher.launch(perms.toTypedArray())
    }

    private fun askVpn() {
        val i = VpnService.prepare(this)
        if (i != null) vpnLauncher.launch(i) else startMonitor()
    }

    private fun startMonitor() {
        prefs.enabled = true
        ContextCompat.startForegroundService(this, Intent(this, MonitorService::class.java))
    }

    private fun onStop() {
        prefs.enabled = false
        stopService(Intent(this, MonitorService::class.java))
        startService(Intent(this, BlockVpnService::class.java).setAction(BlockVpnService.ACTION_STOP))
    }
}
