package com.example.pizzeriaapp

import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

internal enum class DemoAccount(val email: String, val title: String, val recoveryHash: String) {
    ADMIN("admin@pizza.cl", "Administración",
        "958f0be9dda03498fe37abe6c6b69c655b2e1a5993ac3f8980874cc1f85d73e43725f05bd76c308104d02be40d9adb63"),
    CUSTOMER("cliente@pizza.cl", "Cliente",
        "34df6d32de00bd0c1785811e063e7316c57d05f8913f549085101ae60a427878f185fe2b4d0192ad0cb9bf3714d55b12"),
    DRIVER("repartidor@pizza.cl", "Repartidor A",
        "7a0072e1ed35131c741d1d7c11774ec7797e2799a74507df26c500e22506ee599eaedba3298f4e2ba35046873ddceaa8"),
    DRIVER_B("repartidor.b@pizza.cl", "Repartidor B",
        "508d8f3c9bd3b0c4565ce6b30f045dc37aaccbb904229dcf13a2000b42c822fc1fbe00c60aece82d5f9960ca253f6f35"),
    DRIVER_C("repartidor.c@pizza.cl", "Repartidor C",
        "478c4fc11908759131a00e33d0c7b06498c63e8145e1ffcb0cd45c33307d4a174bd07b06d8b0b942fa4765b333f9e0d4");

    val isDriver get() = this != ADMIN && this != CUSTOMER

    fun canView(customerEmail: String, driver: String?): Boolean = when (this) {
        ADMIN -> true
        CUSTOMER -> email.equals(customerEmail.trim(), ignoreCase = true)
        DRIVER, DRIVER_B, DRIVER_C -> driver == title
    }

    companion object {
        fun find(input: String) = entries.find { it.email.equals(input.trim(), ignoreCase = true) }
    }
}

// Solo para la demostración local. La clave inicial es pública y se reemplaza al recuperar la cuenta.
internal object DemoPassword {
    const val INITIAL = "Pizza1234"
    private const val ITERATIONS = 120_000

    fun encode(password: String): String {
        val salt = ByteArray(16).also(SecureRandom()::nextBytes)
        return (salt + derive(password, salt)).joinToString("") { "%02x".format(it) }
    }

    fun matches(password: String, record: String?): Boolean {
        if (record == null) return password == INITIAL
        if (record.length != 96 || record.any { it.digitToIntOrNull(16) == null }) return false
        val bytes = record.chunked(2).map { it.toInt(16).toByte() }.toByteArray()
        return MessageDigest.isEqual(bytes.copyOfRange(16, 48), derive(password, bytes.copyOf(16)))
    }

    private fun derive(password: String, salt: ByteArray): ByteArray {
        val spec = PBEKeySpec(password.toCharArray(), salt, ITERATIONS, 256)
        return try {
            SecretKeyFactory.getInstance("PBKDF2WithHmacSHA1").generateSecret(spec).encoded
        } finally {
            spec.clearPassword()
        }
    }
}
