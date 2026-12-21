package com.rotafacil.app

import android.app.Activity
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.view.View
import android.widget.*
import com.google.android.gms.auth.api.signin.GoogleSignIn
import com.google.android.gms.auth.api.signin.GoogleSignInOptions
import com.google.android.gms.common.api.ApiException
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseException
import com.google.firebase.auth.*
import com.google.firebase.firestore.FirebaseFirestore
import java.util.concurrent.TimeUnit

/** Entrada: Google -> SMS -> bônus único por número de telefone. */
class LoginActivity : Activity() {
    private lateinit var box: LinearLayout
    private var vid: String? = null
    private var ok = false
    private val auth get() = FirebaseAuth.getInstance()

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        ok = FirebaseApp.getApps(this).isNotEmpty()
        val d = resources.displayMetrics.density
        box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding((28*d).toInt(), (90*d).toInt(), (28*d).toInt(), (24*d).toInt()) }
        setContentView(box)
        val u = if (ok) auth.currentUser else null
        when {
            u?.phoneNumber != null -> entrar()
            u != null -> telaTelefone()
            else -> telaInicial()
        }
    }

    private fun titulo(t: String, s: String) {
        box.addView(TextView(this).apply { text = t; textSize = 28f; setTextColor(Color.parseColor("#1F3A5F")) })
        box.addView(TextView(this).apply { text = s; textSize = 16f; setPadding(0, 12, 0, 24) })
    }
    private fun botao(t: String, cor: String, f: () -> Unit) = Button(this).apply {
        text = t; setTextColor(Color.WHITE); setBackgroundColor(Color.parseColor(cor)); setOnClickListener { f() } }
        .also { box.addView(it, LinearLayout.LayoutParams(-1, 150).apply { topMargin = 24 }) }
    private fun msg(t: String) = Toast.makeText(this, t, Toast.LENGTH_LONG).show()

    private fun telaInicial() {
        box.removeAllViews(); titulo("Rota Fácil", "Entre com sua conta Google para começar.")
        if (!ok) {
            titulo("", "Firebase não configurado (falta o google-services.json). Modo de teste.")
            botao("ENTRAR SEM LOGIN (TESTE)", "#1F3A5F") {
                val p = getSharedPreferences("rf", MODE_PRIVATE)
                if (!p.getBoolean("teste", false)) { p.edit().putBoolean("teste", true).apply(); Repo.setCredits(this, Repo.credits(this) + 7) }
                entrar() }
            return
        }
        botao("ENTRAR COM GOOGLE", "#FB8C00") { google() }
    }

    private fun google() {
        val id = resources.getIdentifier("default_web_client_id", "string", packageName)
        val opt = GoogleSignInOptions.Builder(GoogleSignInOptions.DEFAULT_SIGN_IN).requestIdToken(getString(id)).requestEmail().build()
        val c = GoogleSignIn.getClient(this, opt)
        c.signOut().addOnCompleteListener { startActivityForResult(c.signInIntent, 7) }
    }

    override fun onActivityResult(r: Int, res: Int, d: Intent?) {
        super.onActivityResult(r, res, d)
        if (r != 7) return
        try {
            val acc = GoogleSignIn.getSignedInAccountFromIntent(d).getResult(ApiException::class.java)
            auth.signInWithCredential(GoogleAuthProvider.getCredential(acc.idToken, null))
                .addOnSuccessListener { val ph = auth.currentUser?.phoneNumber; if (ph != null) bonus(ph) else telaTelefone() }
                .addOnFailureListener { msg("Falha no login: ${it.message}") }
        } catch (e: Exception) { msg("Login cancelado") }
    }

    private fun telaTelefone() {
        box.removeAllViews(); titulo("Verificar celular", "Vamos enviar um código por SMS. Use o formato +55 DDD número, sem espaços.")
        val et = EditText(this).apply { hint = "+5511999999999"; inputType = 3; isSingleLine = true }
        box.addView(et)
        botao("ENVIAR CÓDIGO POR SMS", "#FB8C00") {
            val n = et.text.toString().trim()
            if (!n.startsWith("+") || n.length < 12) return@botao msg("Digite no formato +5511999999999")
            val o = PhoneAuthOptions.newBuilder(auth).setPhoneNumber(n).setTimeout(60L, TimeUnit.SECONDS).setActivity(this)
                .setCallbacks(object : PhoneAuthProvider.OnVerificationStateChangedCallbacks() {
                    override fun onVerificationCompleted(c: PhoneAuthCredential) { vincular(c) }
                    override fun onVerificationFailed(e: FirebaseException) { msg("Erro ao enviar SMS: ${e.message}") }
                    override fun onCodeSent(id: String, t: PhoneAuthProvider.ForceResendingToken) { vid = id; telaCodigo() }
                }).build()
            PhoneAuthProvider.verifyPhoneNumber(o)
        }
    }

    private fun telaCodigo() {
        box.removeAllViews(); titulo("Digite o código", "Enviamos um SMS com 6 dígitos.")
        val et = EditText(this).apply { hint = "000000"; inputType = 2; isSingleLine = true }
        box.addView(et)
        botao("CONFIRMAR", "#FB8C00") { vincular(PhoneAuthProvider.getCredential(vid ?: "", et.text.toString().trim())) }
    }

    private fun vincular(c: PhoneAuthCredential) {
        val u = auth.currentUser ?: return telaInicial()
        u.linkWithCredential(c)
            .addOnSuccessListener { bonus(it.user?.phoneNumber ?: "") }
            .addOnFailureListener { e ->
                if (e is FirebaseAuthUserCollisionException) { msg("Este número já está cadastrado em outra conta."); auth.signOut(); telaInicial() }
                else msg("Código inválido: ${e.message}")
            }
    }

    /** Só um bônus por número: o documento bonus/{telefone} só pode ser criado uma vez. */
    private fun bonus(fone: String) {
        if (fone.isEmpty()) return telaTelefone()
        val db = FirebaseFirestore.getInstance(); val ref = db.collection("bonus").document(fone)
        db.runTransaction { t ->
            if (t.get(ref).exists()) false
            else { t.set(ref, mapOf("uid" to auth.currentUser!!.uid, "email" to auth.currentUser!!.email, "em" to System.currentTimeMillis())); true }
        }.addOnSuccessListener { novo ->
            if (novo) { Repo.setCredits(this, Repo.credits(this) + 7); msg("Bônus de 7 créditos liberado!") } else msg("O bônus já foi usado neste número.")
            entrar()
        }.addOnFailureListener { msg("Sem conexão para liberar o bônus: ${it.message}"); entrar() }
    }

    private fun entrar() { startActivity(Intent(this, MainActivity::class.java)); finish() }
}
