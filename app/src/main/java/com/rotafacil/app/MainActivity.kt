package com.rotafacil.app

import android.Manifest
import android.content.ContentValues
import android.os.Environment
import android.provider.MediaStore
import android.app.Activity
import android.content.Intent
import android.media.projection.MediaProjectionManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast
import androidx.core.content.ContextCompat
import com.google.mlkit.vision.codescanner.GmsBarcodeScanning
import org.json.JSONObject

/** Tela principal = o mesmo visual da amostra (assets/index.html) + funções nativas. */
class MainActivity : Activity() {
    private lateinit var web: WebView

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        web = WebView(this)
        setContentView(web)
        web.settings.javaScriptEnabled = true
        web.settings.domStorageEnabled = true
        web.webChromeClient = WebChromeClient()
        web.webViewClient = WebViewClient()
        web.addJavascriptInterface(Bridge(), "Android")
        web.loadUrl("file:///android_asset/index.html")
    }

    inner class Bridge {
        @JavascriptInterface fun getCredits(): Int = Repo.credits(this@MainActivity)
        @JavascriptInterface fun getPhoneNumber(): String = getSharedPreferences("rf", MODE_PRIVATE).getString("phone", "") ?: ""
        @JavascriptInterface fun abrirPainelAdmin() { runOnUiThread { startActivity(Intent(this@MainActivity, AdminActivity::class.java)) } }
        @JavascriptInterface fun setCredits(n: Int) { Repo.setCredits(this@MainActivity, n) }
        @JavascriptInterface fun capturar() { runOnUiThread { start() } }
        @JavascriptInterface fun abrir(u: String) { runOnUiThread {
            try { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(u))) }
            catch (e: Exception) { Toast.makeText(this@MainActivity, "Não foi possível abrir", Toast.LENGTH_SHORT).show() } } }
        @JavascriptInterface fun escanear() { runOnUiThread { scan() } }
        @JavascriptInterface fun salvarCsv(nome: String, txt: String) { runOnUiThread { salvar(nome, txt) } }
    }

    override fun onNewIntent(i: Intent) {
        super.onNewIntent(i)
        i.getStringExtra("fim")?.let { web.evaluateJavascript("window.onEnderecos($it)", null) }
    }

    override fun onBackPressed() { if (web.canGoBack()) web.goBack() else super.onBackPressed() }

    private fun salvar(nome: String, txt: String) {
        if (Build.VERSION.SDK_INT < 29) {
            startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, txt), "Enviar CSV")); return
        }
        val v = ContentValues().apply {
            put(MediaStore.Downloads.DISPLAY_NAME, nome); put(MediaStore.Downloads.MIME_TYPE, "text/csv")
            put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS)
        }
        val uri = contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, v) ?: return
        contentResolver.openOutputStream(uri)?.use { it.write(txt.toByteArray(Charsets.UTF_8)) }
        Toast.makeText(this, "Salvo em Downloads: $nome", Toast.LENGTH_LONG).show()
        startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/csv")
            .putExtra(Intent.EXTRA_STREAM, uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION), "Abrir no Spoke"))
    }

    private fun scan() {
        GmsBarcodeScanning.getClient(this).startScan()
            .addOnSuccessListener { r -> web.evaluateJavascript("window.onCodigo(" + JSONObject.quote(r.rawValue ?: "") + ")", null) }
            .addOnFailureListener { Toast.makeText(this, "Leitura cancelada", Toast.LENGTH_SHORT).show() }
    }

    private fun start() {
        if (!Settings.canDrawOverlays(this)) {
            Toast.makeText(this, "Permita exibir sobre outros apps e toque em Mapear de novo", Toast.LENGTH_LONG).show()
            startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName"))); return
        }
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != 0) {
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 1); return
        }
        val mpm = getSystemService(MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
        startActivityForResult(mpm.createScreenCaptureIntent(), 42)
    }

    override fun onRequestPermissionsResult(r: Int, p: Array<out String>, g: IntArray) { super.onRequestPermissionsResult(r, p, g); start() }

    override fun onActivityResult(req: Int, res: Int, data: Intent?) {
        super.onActivityResult(req, res, data)
        if (req == 42 && res == RESULT_OK && data != null) {
            Repo.addresses.clear()
            ContextCompat.startForegroundService(this, Intent(this, CaptureService::class.java).putExtra("code", res).putExtra("data", data))
            moveTaskToBack(true)
        }
    }
}
