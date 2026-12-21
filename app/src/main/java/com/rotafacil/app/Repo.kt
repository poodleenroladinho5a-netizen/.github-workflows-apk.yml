package com.rotafacil.app

import android.content.Context
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

object Repo {
    class Entrega(var e: String, var id: String = "", var c: String = "", var cep: String = "")

    val addresses = LinkedHashMap<String, Entrega>()
    var onChange: (() -> Unit)? = null

    private val rx = Regex("(?i)^(rua|r\\.|av\\.?|avenida|travessa|tv\\.|alameda|al\\.|estrada|rodovia|rod\\.|pra[cç]a|p[cç]a\\.?|largo|beco)\\s.+")
    private val cepRx = Regex("\\b\\d{5}-?\\d{3}\\b")
    private val idRx = Regex("\\b[A-Z]{1,2}-\\d{1,4}\\b")
    private val compRx = Regex("(?i)^(condom[ií]nio|edif[ií]cio|edf|pr[eé]dio|apto?|apartamento|bloco|casa|conjunto|sala|loja|ref)\\b")
    private val endA = Regex("^(.*?),\\s*(\\d+[A-Za-z]?|s/?n)\\b.*$", RegexOption.IGNORE_CASE)
    private val endB = Regex("^(.*\\D)[\\s-]+(\\d+[A-Za-z]?)$")
    /** Deixa sempre no padrão "Rua Nome, 123" (só rua e número). */
    fun normaliza(x: String): String {
        val t = x.trim().replace(Regex("\\s+"), " ")
        val m = endA.find(t) ?: endB.find(t) ?: return t
        return m.groupValues[1].trim().trimEnd(',', '-', ' ') + ", " + m.groupValues[2].uppercase()
    }
    private fun key(t: String) = t.lowercase().replace(Regex("[^a-z0-9]"), "")

    /** Recebe as linhas de UMA captura (de cima para baixo). Cada endereço junta o CEP, o ID e o complemento que vêm logo abaixo dele. */
    fun addBlock(lines: List<String>): Int {
        var novos = 0
        var cur: Entrega? = null
        fun flush() {
            val c = cur ?: return
            val old = addresses[key(c.e)]
            if (old == null) { addresses[key(c.e)] = c; novos++ }
            else { if (old.id.isEmpty()) old.id = c.id; if (old.c.isEmpty()) old.c = c.c; if (old.cep.isEmpty()) old.cep = c.cep }
            cur = null
        }
        for (raw in lines) {
            val t = raw.trim().replace(Regex("\\s+"), " ")
            if (rx.matches(t)) { flush(); cur = Entrega(normaliza(t)); continue }
            val c = cur ?: continue
            cepRx.find(t)?.let { if (c.cep.isEmpty()) c.cep = it.value.replace("-", "") }
            idRx.find(t)?.let { if (c.id.isEmpty()) c.id = it.value }
            if (c.c.isEmpty() && compRx.containsMatchIn(t)) c.c = t
        }
        flush()
        onChange?.invoke()
        return novos
    }

    fun sortedEntregas(): List<Entrega> = addresses.values.sortedWith(
        compareBy({ it.e.replace(Regex("[\\d,\\-].*$"), "").trim().lowercase() },
                  { Regex("\\d+").find(it.e)?.value?.toInt() ?: Int.MAX_VALUE }))

    fun sorted(): List<String> = sortedEntregas().map { it.e }

    private fun prefs(c: Context) = c.getSharedPreferences("rf", Context.MODE_PRIVATE)
    fun credits(c: Context) = prefs(c).getInt("credits", 0)
    fun setCredits(c: Context, v: Int) = prefs(c).edit().putInt("credits", v).apply()

    // >>> TROQUE ESTES DOIS VALORES ANTES DE GERAR O APK <<<
    const val ADMIN_PIN = "05078787"
    private const val SECRET = "troque-esta-chave-secreta"

    private fun sign(id: String, n: Int): String {
        val m = Mac.getInstance("HmacSHA256"); m.init(SecretKeySpec(SECRET.toByteArray(), "HmacSHA256"))
        return m.doFinal("$id:$n".toByteArray()).joinToString("") { "%02X".format(it) }.take(10)
    }

    fun makeCode(c: Context, n: Int): String {
        val abc = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
        val id = (1..6).map { abc.random() }.joinToString("")
        val code = "RF-$id-$n-${sign(id, n)}"
        val h = prefs(c).getStringSet("gerados", emptySet())!!.toMutableSet(); h.add(code)
        prefs(c).edit().putStringSet("gerados", h).apply()
        return code
    }

    fun generated(c: Context): List<String> = prefs(c).getStringSet("gerados", emptySet())!!.toList().sorted()

    /** Retorna créditos adicionados, ou 0 se o código for inválido/já usado. */
    fun redeem(c: Context, raw: String): Int {
        val p = raw.trim().uppercase().split("-")
        if (p.size != 4 || p[0] != "RF") return 0
        val n = p[2].toIntOrNull() ?: return 0
        if (n < 1 || sign(p[1], n) != p[3]) return 0
        val used = prefs(c).getStringSet("usados", emptySet())!!.toMutableSet()
        if (!used.add(p[1])) return 0
        prefs(c).edit().putStringSet("usados", used).apply()
        setCredits(c, credits(c) + n); return n
    }
}
