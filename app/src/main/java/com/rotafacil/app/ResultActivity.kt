package com.rotafacil.app

import android.app.Activity
import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.widget.*

class ResultActivity : Activity() {
    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        val list = Repo.sorted()
        val d = resources.displayMetrics.density
        val root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding((16*d).toInt(), (40*d).toInt(), (16*d).toInt(), (16*d).toInt()) }
        root.addView(TextView(this).apply { text = "Rota: ${list.size} paradas"; textSize = 24f; setTextColor(Color.parseColor("#1F3A5F")) })
        root.addView(TextView(this).apply { text = "Confira os endereços antes de sair. Toque para abrir no mapa." })
        val lv = ListView(this).apply { adapter = ArrayAdapter(this@ResultActivity, android.R.layout.simple_list_item_1, list.mapIndexed { i, s -> "${i + 1}. $s" })
            setOnItemClickListener { _, _, i, _ -> startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0?q=" + Uri.encode(list[i])))) } }
        root.addView(lv, LinearLayout.LayoutParams(-1, 0, 1f))
        root.addView(Button(this).apply { text = "COMPARTILHAR PLANILHA (CSV)"; setOnClickListener {
            val csv = "ordem;endereco\n" + list.mapIndexed { i, s -> "${i + 1};\"$s\"" }.joinToString("\n")
            startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/csv").putExtra(Intent.EXTRA_TEXT, csv), "Enviar rota")) } })
        setContentView(root)
    }
}
