package com.rotafacil.app

import android.app.Activity
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.widget.*
import com.google.firebase.firestore.FirebaseFirestore

class AdminActivity : Activity() {
    private lateinit var hist: ListView
    private lateinit var saldo: TextView
    private lateinit var phones: TextView
    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        val d=resources.displayMetrics.density
        val root=LinearLayout(this).apply { orientation=LinearLayout.VERTICAL; setPadding((20*d).toInt(),(36*d).toInt(),(20*d).toInt(),(16*d).toInt()) }
        root.addView(TextView(this).apply { text="Painel corporativo • Rota Fácil"; textSize=24f; setTextColor(Color.rgb(31,58,95)) })
        saldo=TextView(this).apply { textSize=18f }; root.addView(saldo)
        val n=EditText(this).apply { hint="Quantidade de créditos"; inputType=2; setText("10") }; root.addView(n)
        root.addView(Button(this).apply { text="ADICIONAR CRÉDITOS AO PROPRIETÁRIO"; setOnClickListener {
            val q=n.text.toString().toIntOrNull()?.takeIf { it in 1..10000 } ?: return@setOnClickListener toast("Quantidade inválida")
            Repo.setCredits(this@AdminActivity,Repo.credits(this@AdminActivity)+q); refresh(); toast("+$q créditos")
        }})
        root.addView(Button(this).apply { text="GERAR CÓDIGO DE RECARGA"; setBackgroundColor(Color.rgb(251,140,0)); setTextColor(Color.WHITE); setOnClickListener {
            val q=n.text.toString().toIntOrNull()?.takeIf { it in 1..10000 } ?: return@setOnClickListener toast("Quantidade inválida")
            val code=Repo.makeCode(this@AdminActivity,q); refresh()
            startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT,"Código de recarga ($q créditos): $code"),"Compartilhar código"))
        }})
        root.addView(TextView(this).apply { text="Números cadastrados por SMS"; textSize=19f; setPadding(0,(18*d).toInt(),0,(6*d).toInt()) })
        phones=TextView(this).apply { text="Carregando cadastro..."; textSize=14f }; root.addView(phones)
        root.addView(Button(this).apply { text="ATUALIZAR LISTA DE TELEFONES"; setOnClickListener { carregarTelefones() } })
        root.addView(TextView(this).apply { text="Códigos de recarga gerados"; setPadding(0,(16*d).toInt(),0,0) })
        hist=ListView(this); root.addView(hist,LinearLayout.LayoutParams(-1,0,1f))
        setContentView(root); refresh(); carregarTelefones()
    }
    private fun carregarTelefones() {
        FirebaseFirestore.getInstance().collection("sms").get()
            .addOnSuccessListener { snap ->
                val list=snap.documents.mapNotNull { it.getString("phone") }.distinct().sorted()
                phones.text=if(list.isEmpty()) "Nenhum telefone cadastrado." else "Total: ${list.size}\n"+list.joinToString("\n")
            }.addOnFailureListener { phones.text="Falha ao carregar. Verifique as regras do Firestore e a conexão." }
    }
    private fun refresh() {
        saldo.text="Saldo do aparelho: ${Repo.credits(this)} créditos"
        val list=Repo.generated(this)
        hist.adapter=ArrayAdapter(this,android.R.layout.simple_list_item_1,list)
        hist.setOnItemClickListener { _,_,i,_ -> startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT,list[i]),"Compartilhar código")) }
    }
    private fun toast(t:String)=Toast.makeText(this,t,Toast.LENGTH_SHORT).show()
}
