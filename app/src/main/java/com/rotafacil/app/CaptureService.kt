package com.rotafacil.app

import android.app.*
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.*
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.ImageReader
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.view.Gravity
import android.view.WindowManager
import android.widget.Button
import android.widget.LinearLayout
import android.widget.Toast
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions

class CaptureService : Service() {
    private var projection: MediaProjection? = null
    private var reader: ImageReader? = null
    private var vd: VirtualDisplay? = null
    private var bar: LinearLayout? = null
    private lateinit var wm: WindowManager
    private lateinit var capBtn: Button
    private val h = Handler(Looper.getMainLooper())
    private val rec = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
    private var w = 0; private var hh = 0; private var dpi = 0

    override fun onBind(i: Intent?): IBinder? = null

    override fun onStartCommand(i: Intent?, f: Int, s: Int): Int {
        if (i == null || projection != null) return START_NOT_STICKY
        val ch = "cap"
        (getSystemService(NOTIFICATION_SERVICE) as NotificationManager).createNotificationChannel(NotificationChannel(ch, "Captura", NotificationManager.IMPORTANCE_LOW))
        val n = Notification.Builder(this, ch).setContentTitle("Rota Fácil").setContentText("Capturando endereços").setSmallIcon(android.R.drawable.ic_menu_camera).build()
        if (Build.VERSION.SDK_INT >= 29) startForeground(1, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION) else startForeground(1, n)

        val mpm = getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
        projection = mpm.getMediaProjection(i.getIntExtra("code", Activity.RESULT_OK), i.getParcelableExtra("data")!!)
        projection!!.registerCallback(object : MediaProjection.Callback() { override fun onStop() { stopSelf() } }, h)

        wm = getSystemService(WINDOW_SERVICE) as WindowManager
        val m = resources.displayMetrics; w = m.widthPixels; hh = m.heightPixels; dpi = m.densityDpi
        reader = ImageReader.newInstance(w, hh, PixelFormat.RGBA_8888, 2)
        vd = projection!!.createVirtualDisplay("rf", w, hh, dpi, DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR, reader!!.surface, null, h)
        showBar()
        return START_NOT_STICKY
    }

    private fun showBar() {
        capBtn = Button(this).apply { text = "CAPTURAR (0)"; setBackgroundColor(Color.parseColor("#FB8C00")); setTextColor(Color.WHITE); setOnClickListener { capture() } }
        val fim = Button(this).apply { text = "FIM"; setBackgroundColor(Color.parseColor("#1F3A5F")); setTextColor(Color.WHITE); setOnClickListener { finish() } }
        bar = LinearLayout(this).apply { addView(capBtn); addView(fim) }
        val lp = WindowManager.LayoutParams(-2, -2, WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL, PixelFormat.TRANSLUCENT)
            .apply { gravity = Gravity.BOTTOM or Gravity.END; y = 220 }
        wm.addView(bar, lp)
        Repo.onChange = { h.post { capBtn.text = "CAPTURAR (${Repo.addresses.size})" } }
    }

    private fun capture() {
        bar?.visibility = android.view.View.INVISIBLE // não aparece na foto
        h.postDelayed({
            val img = reader?.acquireLatestImage()
            bar?.visibility = android.view.View.VISIBLE
            if (img == null) { Toast.makeText(this, "Tente de novo", Toast.LENGTH_SHORT).show(); return@postDelayed }
            val p = img.planes[0]; val rowPad = p.rowStride - p.pixelStride * w
            val bmp = Bitmap.createBitmap(w + rowPad / p.pixelStride, hh, Bitmap.Config.ARGB_8888)
            bmp.copyPixelsFromBuffer(p.buffer); img.close()
            val crop = Bitmap.createBitmap(bmp, 0, 0, w, hh)
            rec.process(InputImage.fromBitmap(crop, 0)).addOnSuccessListener { t ->
                val linhas = t.textBlocks.flatMap { it.lines }
                    .sortedWith(compareBy<com.google.mlkit.vision.text.Text.Line>({ it.boundingBox?.top ?: 0 }, { it.boundingBox?.left ?: 0 }))
                    .map { it.text }
                val novos = Repo.addBlock(linhas)
                Toast.makeText(this, "+$novos endereços", Toast.LENGTH_SHORT).show()
            }
        }, 200)
    }

    private fun finish() {
        val arr = org.json.JSONArray()
        Repo.sortedEntregas().forEach { arr.put(org.json.JSONObject().put("e", it.e).put("id", it.id).put("c", it.c).put("cep", it.cep)) }
        startActivity(Intent(this, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            .putExtra("fim", arr.toString()))
        stopSelf()
    }

    override fun onDestroy() {
        Repo.onChange = null
        bar?.let { try { wm.removeView(it) } catch (_: Exception) {} }
        vd?.release(); reader?.close(); projection?.stop(); super.onDestroy()
    }
}
