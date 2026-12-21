package com.rotafacil.app

import android.app.Activity
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.widget.*

class AdminActivity : Activity() {
    private lateinit var hist: ListView
    private lateinit var saldo: TextView

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        val d = resources.displayMetrics.density
        val root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding((20*d).toInt(), (40*d).toInt(), (20*d).toInt(), (16*d).toInt()) }
        root.addView(TextView(this).apply { text = "Painel corporativo"; textSize = 26f; setTextColor(Color.parseColor("#1F3A5F")) })
        saldo = TextView(this).apply { textSize = 18f }; root.addView(saldo)
        val n = EditText(this).apply { hint = "Quantidade de créditos"; inputType = 2; isSingleLine = true; setText("10") }
        root.addView(n)
        fun qtd() = n.text.toString().toIntOrNull()?.takeIf { it in 1..10000 }
        root.addView(Button(this).apply { text = "ADICIONAR PARA MIM"; setOnClickListener {
            val q = qtd() ?: return@setOnClickListener toast("Quantidade inválida")
            Repo.setCredits(this@AdminActivity, Repo.credits(this@AdminActivity) + q); refresh(); toast("+$q créditos para você") } })
        root.addView(Button(this).apply { text = "GERAR CÓDIGO PARA OUTRA PESSOA"; setBackgroundColor(Color.parseColor("#FB8C00")); setTextColor(Color.WHITE); setOnClickListener {
            val q = qtd() ?: return@setOnClickListener toast("Quantidade inválida")
            val code = Repo.makeCode(this@AdminActivity, q); refresh()
            startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain")
                .putExtra(Intent.EXTRA_TEXT, "Seu código de recarga ($q créditos): $code\nAbra o app, cole em \"Resgatar código\"."), "Enviar código")) } })
        root.addView(TextView(this).apply { text = "Códigos gerados (toque para reenviar)"; setPadding(0, (16*d).toInt(), 0, 0) })
        hist = ListView(this); root.addView(hist, LinearLayout.LayoutParams(-1, 0, 1f))
        setContentView(root); refresh()
    }

    private fun refresh() {
        saldo.text = "Seu saldo: ${Repo.credits(this)} créditos"
        val l = Repo.generated(this)
        hist.adapter = ArrayAdapter(this, android.R.layout.simple_list_item_1, l)
        hist.setOnItemClickListener { _, _, i, _ -> startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, l[i]), "Enviar código")) }
    }
    private fun toast(t: String) = Toast.makeText(this, t, Toast.LENGTH_SHORT).show()
}
