package com.rotafacil.app

import android.app.Activity
import android.graphics.Color
import android.os.Bundle
import android.widget.*
import com.google.mlkit.vision.codescanner.GmsBarcodeScanning

class BipagemActivity : Activity() {
    private val codes = ArrayList<String>()
    private val ok = HashSet<String>()
    private lateinit var info: TextView
    private lateinit var list: ListView
    private lateinit var bar: ProgressBar

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        val d = resources.displayMetrics.density
        val root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding((20*d).toInt(), (40*d).toInt(), (20*d).toInt(), (16*d).toInt()) }
        root.addView(TextView(this).apply { text = "Sessão de Bipagem"; textSize = 26f; setTextColor(Color.parseColor("#1F3A5F")) })
        val et = EditText(this).apply { hint = "Cole os códigos, um por linha"; minLines = 4; gravity = android.view.Gravity.TOP }
        root.addView(et)
        info = TextView(this).apply { textSize = 18f }
        bar = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal)
        list = ListView(this)
        root.addView(Button(this).apply { text = "COMEÇAR"; setOnClickListener {
            codes.clear(); ok.clear()
            codes.addAll(et.text.lines().map { it.trim() }.filter { it.isNotEmpty() }.distinct())
            refresh() } })
        root.addView(Button(this).apply { text = "BIPAR PACOTE (câmera)"; setBackgroundColor(Color.parseColor("#FB8C00")); setTextColor(Color.WHITE); setOnClickListener { scan() } })
        root.addView(info); root.addView(bar)
        root.addView(list, LinearLayout.LayoutParams(-1, 0, 1f))
        setContentView(root)
    }

    private fun scan() {
        if (codes.isEmpty()) { toast("Cole os códigos e toque em COMEÇAR"); return }
        GmsBarcodeScanning.getClient(this).startScan()
            .addOnSuccessListener { r ->
                val v = (r.rawValue ?: "").trim()
                when {
                    v !in codes -> toast("❌ Código fora da rota")
                    !ok.add(v) -> toast("Já bipado")
                    else -> { toast("✓ Ok"); refresh() }
                }
            }
            .addOnFailureListener { toast("Leitura cancelada") }
    }

    private fun refresh() {
        info.text = "${ok.size} de ${codes.size} pacotes"
        bar.max = maxOf(codes.size, 1); bar.progress = ok.size
        list.adapter = ArrayAdapter(this, android.R.layout.simple_list_item_1, codes.map { (if (it in ok) "✓ " else "○ ") + it })
        if (codes.isNotEmpty() && ok.size == codes.size) toast("Todos os pacotes conferidos!")
    }

    private fun toast(t: String) = Toast.makeText(this, t, Toast.LENGTH_SHORT).show()
}
