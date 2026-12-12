package spider.app

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Intent
import android.graphics.Color
import android.graphics.PixelFormat
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.provider.Settings
import android.util.Base64
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.NotificationCompat

class MainActivity : AppCompatActivity() {

    @Suppress("DEPRECATION")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == 888 && resultCode == RESULT_OK && data?.data != null) {
            val uri = data.data!!
            Toast.makeText(this, "Загружаю 3D-паука...", Toast.LENGTH_SHORT).show()
            Thread {
                try {
                    val bytes = contentResolver.openInputStream(uri)?.readBytes()
                    if (bytes != null) {
                        val b64 = Base64.encodeToString(bytes, Base64.NO_WRAP)
                        SpiderService.sendJS("window.loadBase64Glb && window.loadBase64Glb('$b64')")
                    }
                } catch (e: Exception) {}
            }.start()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            try {
                @Suppress("DEPRECATION")
                val maxMode = windowManager.defaultDisplay?.supportedModes?.maxByOrNull { it.refreshRate }
                if (maxMode != null) {
                    window.attributes = window.attributes.apply { preferredDisplayModeId = maxMode.modeId }
                }
            } catch (e: Exception) {}
        }

        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(48, 48, 48, 48)
            setBackgroundColor(0xFF0A0A0F.toInt())
        }

        val title = TextView(this).apply {
            text = "3D Cyber Spider (144 FPS)"
            textSize = 21f
            setTextColor(0xFF00FF88.toInt())
            setPadding(0, 0, 0, 36)
        }

        val btnStart = Button(this).apply {
            text = "Выпустить паука на экран"
            textSize = 15f
            setOnClickListener { checkAndStart() }
        }

        val btnStop = Button(this).apply {
            text = "Убрать с экрана"
            textSize = 14f
            setOnClickListener { stopService(Intent(this@MainActivity, SpiderService::class.java)) }
        }

        val btnGlb = Button(this).apply {
            text = "Загрузить своего паука (.glb)"
            textSize = 14f
            setOnClickListener {
                if (SpiderService.instance == null) {
                    Toast.makeText(this@MainActivity, "Сначала выпусти паука на экран!", Toast.LENGTH_SHORT).show()
                } else {
                    val i = Intent(Intent.ACTION_GET_CONTENT).apply { type = "*/*" }
                    @Suppress("DEPRECATION")
                    startActivityForResult(Intent.createChooser(i, "Выбери .glb файл"), 888)
                }
            }
        }

        val btnTheme = Button(this).apply {
            text = "Сменить окрас паука"
            textSize = 13f
            setOnClickListener { SpiderService.sendJS("window.nextTheme && window.nextTheme()") }
        }

        layout.addView(title)
        layout.addView(btnStart)
        layout.addView(btnStop)
        layout.addView(btnGlb)
        layout.addView(btnTheme)
        setContentView(layout)
    }

    private fun checkAndStart() {
        if (!Settings.canDrawOverlays(this)) {
            Toast.makeText(this, "Разреши показ поверх других окон!", Toast.LENGTH_LONG).show()
            startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")))
            return
        }
        val i = Intent(this, SpiderService::class.java)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) startForegroundService(i) else startService(i)
        moveTaskToBack(true)
    }
}

class SpiderService : Service() {
    private lateinit var wm: WindowManager
    private lateinit var web: WebView
    private lateinit var touchSensor: View
    val mainHandler = Handler(Looper.getMainLooper())

    companion object {
        var instance: SpiderService? = null
        fun sendJS(js: String) {
            instance?.mainHandler?.post {
                if (instance != null && instance!!::web.isInitialized) {
                    instance!!.web.evaluateJavascript(js, null)
                }
            }
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        instance = this
        val chId = "spider_ch"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            getSystemService(NotificationManager::class.java).createNotificationChannel(
                NotificationChannel(chId, "3D Spider", NotificationManager.IMPORTANCE_LOW)
            )
        }
        startForeground(
            2,
            NotificationCompat.Builder(this, chId)
                .setContentTitle("3D Паук активен")
                .setSmallIcon(android.R.drawable.ic_menu_compass)
                .build()
        )

        wm = getSystemService(WINDOW_SERVICE) as WindowManager
        val flag = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }

        val webParams = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            flag,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                    WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                    WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                try {
                    @Suppress("DEPRECATION")
                    val maxMode = wm.defaultDisplay?.supportedModes?.maxByOrNull { it.refreshRate }
                    if (maxMode != null) preferredDisplayModeId = maxMode.modeId
                } catch (e: Exception) {}
            }
        }

        web = WebView(this).apply {
            setBackgroundColor(Color.TRANSPARENT)
            setLayerType(View.LAYER_TYPE_HARDWARE, null)
            settings.apply {
                javaScriptEnabled = true
                domStorageEnabled = true
                allowFileAccess = true
                @Suppress("DEPRECATION")
                allowFileAccessFromFileURLs = true
                @Suppress("DEPRECATION")
                allowUniversalAccessFromFileURLs = true
            }
            webViewClient = WebViewClient()
            loadUrl("file:///android_asset/index.html")
        }

        val sensorParams = WindowManager.LayoutParams(
            1, 1, flag,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                    WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
        }

        touchSensor = View(this).apply {
            setOnTouchListener { _, e ->
                if (e.action == MotionEvent.ACTION_OUTSIDE) {
                    web.evaluateJavascript("window.onScreenTap && window.onScreenTap(${e.rawX}, ${e.rawY})", null)
                }
                false
            }
        }

        wm.addView(web, webParams)
        wm.addView(touchSensor, sensorParams)
    }

    override fun onDestroy() {
        super.onDestroy()
        instance = null
        if (::web.isInitialized) {
            wm.removeView(web)
            web.destroy()
        }
        if (::touchSensor.isInitialized) {
            wm.removeView(touchSensor)
        }
    }
}
