package com.mist.upilauncher

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast

data class UpiTarget(
    val pa: String,
    val pn: String,
    val amount: String = "",
    val note: String = ""
) {
    fun buildUri(finalAmount: String, finalNote: String): Uri {
        val builder = Uri.Builder()
            .scheme("upi")
            .authority("pay")
            .appendQueryParameter("pa", pa)
            .appendQueryParameter("pn", pn.ifBlank { pa })
            .appendQueryParameter("cu", "INR")
        if (finalAmount.isNotBlank()) {
            builder.appendQueryParameter("am", finalAmount)
        }
        if (finalNote.isNotBlank()) {
            builder.appendQueryParameter("tn", finalNote)
        }
        return builder.build()
    }
}

object UpiUtils {
    fun parseUpiQr(rawValue: String): UpiTarget? {
        if (!rawValue.startsWith("upi://pay", ignoreCase = true)) return null
        val uri = Uri.parse(rawValue)
        val pa = uri.getQueryParameter("pa") ?: return null
        val pn = uri.getQueryParameter("pn") ?: pa
        val am = uri.getQueryParameter("am") ?: ""
        val tn = uri.getQueryParameter("tn") ?: ""
        return UpiTarget(pa = pa, pn = pn, amount = am, note = tn)
    }

    fun launchUpiApp(context: Context, uri: Uri, packageName: String? = null) {
        val intent = Intent(Intent.ACTION_VIEW, uri).apply {
            if (!packageName.isNullOrBlank()) {
                setPackage(packageName)
            }
        }
        try {
            if (packageName != null) {
                context.startActivity(intent)
            } else {
                context.startActivity(Intent.createChooser(intent, "Pay with"))
            }
        } catch (e: Exception) {
            Toast.makeText(
                context,
                "App not installed — opening default UPI chooser",
                Toast.LENGTH_SHORT
            ).show()
            try {
                context.startActivity(
                    Intent.createChooser(Intent(Intent.ACTION_VIEW, uri), "Pay with")
                )
            } catch (_: Exception) {
                Toast.makeText(context, "No UPI app found on this device", Toast.LENGTH_LONG).show()
            }
        }
    }
}

data class UpiAppOption(val label: String, val packageName: String)

val KNOWN_UPI_APPS = listOf(
    UpiAppOption("Google Pay", "com.google.android.apps.nbu.paisa.user"),
    UpiAppOption("PhonePe", "com.phonepe.app"),
    UpiAppOption("BHIM", "in.org.npci.upiapp"),
    UpiAppOption("Paytm", "net.one97.paytm")
)
