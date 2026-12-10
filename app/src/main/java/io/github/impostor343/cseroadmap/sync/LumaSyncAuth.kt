package io.github.impostor343.cseroadmap.sync

import android.content.Context
import android.content.pm.PackageManager
import android.os.Binder
import android.os.Build
import android.os.Process
import java.security.MessageDigest
import java.util.Locale

/**
 * Offline mutual authentication for Bytewise <-> Luma IPC.
 * Enforces Android signature matching and runtime SHA-256 signing certificate equality.
 */
object LumaSyncAuth {

    fun enforceTrustedCaller(context: Context?) {
        if (context == null) {
            throw SecurityException("Missing context for caller authentication")
        }
        val callingUid = Binder.getCallingUid()
        if (callingUid == Process.myUid()) {
            return
        }
        val pm = context.packageManager
        val packages = pm.getPackagesForUid(callingUid)
        if (packages.isNullOrEmpty()) {
            throw SecurityException("Unable to resolve calling package")
        }
        val matchesLuma = packages.any { it == LumaSyncContract.LUMA_PACKAGE }
        if (!matchesLuma) {
            throw SecurityException("Caller package is not authorized")
        }
        if (!isTrustedLumaSignature(context)) {
            throw SecurityException("Caller signing certificate does not match Bytewise")
        }
    }

    fun isTrustedPeerInstalled(context: Context?): Boolean {
        if (context == null) return false
        return try {
            val pm = context.packageManager
            val provider = pm.resolveContentProvider(LumaSyncContract.LUMA_INGEST_AUTHORITY, 0)
            if (provider == null || provider.packageName != LumaSyncContract.LUMA_PACKAGE) {
                false
            } else {
                isTrustedLumaSignature(context)
            }
        } catch (_: Exception) {
            false
        }
    }

    @Suppress("DEPRECATION")
    fun isTrustedLumaSignature(context: Context): Boolean {
        return try {
            val pm = context.packageManager
            if (pm.checkSignatures(context.packageName, LumaSyncContract.LUMA_PACKAGE) !=
                PackageManager.SIGNATURE_MATCH
            ) {
                return false
            }
            val selfCerts = getCertSha256Set(pm, context.packageName)
            val peerCerts = getCertSha256Set(pm, LumaSyncContract.LUMA_PACKAGE)
            if (selfCerts.isEmpty() || peerCerts.isEmpty()) return false
            selfCerts.any { peerCerts.contains(it) }
        } catch (_: Exception) {
            false
        }
    }

    @Suppress("DEPRECATION")
    private fun getCertSha256Set(pm: PackageManager, packageName: String): Set<String> {
        val out = HashSet<String>()
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                val info = pm.getPackageInfo(packageName, PackageManager.GET_SIGNING_CERTIFICATES)
                val si = info?.signingInfo ?: return out
                val sigs = if (si.hasMultipleSigners()) si.apkContentsSigners else si.signingCertificateHistory
                sigs?.forEach { sig ->
                    sha256Hex(sig.toByteArray())?.let { out.add(it) }
                }
            } else {
                val info = pm.getPackageInfo(packageName, PackageManager.GET_SIGNATURES)
                info?.signatures?.forEach { sig ->
                    sha256Hex(sig.toByteArray())?.let { out.add(it) }
                }
            }
        } catch (_: Exception) {
            // Package not installed or inaccessible
        }
        return out
    }

    fun sha256Hex(data: ByteArray?): String? {
        if (data == null) return null
        return try {
            val md = MessageDigest.getInstance("SHA-256")
            val digest = md.digest(data)
            val sb = StringBuilder(digest.size * 2)
            for (b in digest) {
                sb.append(String.format(Locale.US, "%02x", b.toInt() and 0xff))
            }
            sb.toString()
        } catch (_: Exception) {
            null
        }
    }
}
