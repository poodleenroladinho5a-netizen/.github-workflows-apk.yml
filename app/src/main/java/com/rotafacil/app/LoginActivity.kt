package com.rotafacil.app

import android.app.Activity
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.widget.*
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseException
import com.google.firebase.auth.*
import com.google.firebase.firestore.FirebaseFirestore
import java.util.concurrent.TimeUnit

/** Autenticação exclusivamente por SMS. Não existe bônus nem modo de teste grátis. */
class LoginActivity : Activity() {
    private lateinit var box: LinearLayout
    private var verificationId: String? = null
    private var phone: String = ""
    private val auth get() = FirebaseAuth.getInstance()

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(28, 90, 28, 24)
        }
        setContentView(box)
        if (FirebaseApp.getApps(this).isEmpty()) {
            telaErro("Firebase não configurado. Adicione o arquivo google-services.json do seu projeto.")
            return
        }
        val current = auth.currentUser
        if (current?.phoneNumber != null) registrarEEntrar(current.phoneNumber!!)
        else telaTelefone()
    }

    private fun titulo(t: String, s: String) {
        box.addView(TextView(this).apply { text=t; textSize=27f; setTextColor(Color.rgb(31,58,95)) })
        box.addView(TextView(this).apply { text=s; textSize=16f; setPadding(0,12,0,24) })
    }
    private fun botao(t: String, f: () -> Unit) {
        box.addView(Button(this).apply { text=t; setTextColor(Color.WHITE); setBackgroundColor(Color.rgb(251,140,0)); setOnClickListener { f() } }, LinearLayout.LayoutParams(-1,150).apply { topMargin=20 })
    }
    private fun msg(t: String) = Toast.makeText(this,t,Toast.LENGTH_LONG).show()

    private fun telaErro(s: String) { box.removeAllViews(); titulo("Rota Fácil",s) }
    private fun telaTelefone() {
        box.removeAllViews(); titulo("Entrar com SMS", "Informe seu telefone com código do país. Exemplo: +5581999999999")
        val et=EditText(this).apply { hint="+5581999999999"; inputType=3; isSingleLine=true }
        box.addView(et)
        botao("ENVIAR CÓDIGO POR SMS") {
            phone=et.text.toString().trim()
            if (!phone.startsWith("+") || phone.length !in 12..16) return@botao msg("Informe o telefone no formato +55DDDNUMERO")
            val options=PhoneAuthOptions.newBuilder(auth).setPhoneNumber(phone).setTimeout(60L,TimeUnit.SECONDS).setActivity(this)
                .setCallbacks(object: PhoneAuthProvider.OnVerificationStateChangedCallbacks() {
                    override fun onVerificationCompleted(credential: PhoneAuthCredential) { autenticar(credential) }
                    override fun onVerificationFailed(e: FirebaseException) { msg("Não foi possível enviar o SMS: ${e.localizedMessage}") }
                    override fun onCodeSent(id: String, token: PhoneAuthProvider.ForceResendingToken) { verificationId=id; telaCodigo() }
                }).build()
            PhoneAuthProvider.verifyPhoneNumber(options)
        }
    }
    private fun telaCodigo() {
        box.removeAllViews(); titulo("Confirme seu telefone", "Digite o código de 6 dígitos recebido por SMS.")
        val et=EditText(this).apply { hint="000000"; inputType=2; isSingleLine=true }; box.addView(et)
        botao("CONFIRMAR E ENTRAR") {
            val code=et.text.toString().trim()
            if (code.length!=6) return@botao msg("Digite os 6 números do SMS")
            autenticar(PhoneAuthProvider.getCredential(verificationId ?: return@botao msg("Solicite outro SMS"),code))
        }
    }
    private fun autenticar(credential: PhoneAuthCredential) {
        val task=if (auth.currentUser==null) auth.signInWithCredential(credential) else auth.currentUser!!.linkWithCredential(credential)
        task.addOnSuccessListener { result ->
            val number=result.user?.phoneNumber ?: phone
            registrarEEntrar(number)
        }.addOnFailureListener { e ->
            if (e is FirebaseAuthUserCollisionException) {
                auth.signOut()
                auth.signInWithCredential(credential).addOnSuccessListener { registrarEEntrar(it.user?.phoneNumber ?: phone) }
                    .addOnFailureListener { msg("Falha na autenticação: ${it.localizedMessage}") }
            } else msg("Código inválido ou falha no login: ${e.localizedMessage}")
        }
    }
    /** A lista SMS registra cada telefone uma única vez; nenhum crédito gratuito é concedido. */
    private fun registrarEEntrar(number: String) {
        val user=auth.currentUser ?: return telaTelefone()
        val db=FirebaseFirestore.getInstance()
        val doc=db.collection("sms").document(number)
        db.runTransaction { tr ->
            val old=tr.get(doc)
            val data=hashMapOf<String,Any>("phone" to number,"uid" to user.uid,"lastLoginAt" to System.currentTimeMillis())
            if (!old.exists()) data["createdAt"]=System.currentTimeMillis()
            tr.set(doc,data,com.google.firebase.firestore.SetOptions.merge())
            null
        }.addOnSuccessListener { entrar(number) }
            .addOnFailureListener { msg("Não foi possível registrar o telefone. Verifique sua conexão e tente novamente.") }
    }
    private fun entrar(number: String) {
        getSharedPreferences("rf",MODE_PRIVATE).edit().putString("phone",number).apply()
        startActivity(Intent(this,MainActivity::class.java)); finish()
    }
}
