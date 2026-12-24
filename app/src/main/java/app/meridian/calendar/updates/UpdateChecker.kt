package app.meridian.calendar.updates

import android.content.Context
import android.content.Intent
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.content.pm.Signature
import android.os.Build
import androidx.core.content.FileProvider
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.util.Locale
import javax.net.ssl.HttpsURLConnection

data class UpdateInfo(val versionCode: Int, val fileName: String, val downloadUrl: String, val sizeBytes: Long)
data class VerificationResult(val ok: Boolean, val reason: String)

/** Queries the public GitHub contents API without any embedded token. Fails quietly offline. */
object UpdateChecker {
    private const val REPO = "Cooreo/meridian"
    private const val FOLDER = "app/release"
    private const val API_URL = "https://api.github.com/repos/$REPO/contents/$FOLDER"
    private const val RAW_BASE = "https://raw.githubusercontent.com/$REPO/main/$FOLDER/"
    private val NAME = Regex("^meridian-v(\\d+)\\.apk$")

    fun latestAvailable(): UpdateInfo? {
        val request = URL(API_URL).openConnection() as HttpsURLConnection
        request.connectTimeout = 5_000
        request.readTimeout = 7_000
        request.setRequestProperty("Accept", "application/vnd.github+json")
        request.setRequestProperty("User-Agent", "Meridian-Updater")
        request.responseCode.let { if (it != 200) return null }
        val body = request.inputStream.use { String(it.readBytes(), Charsets.UTF_8) }
        val arr = JSONArray(body)
        var best: UpdateInfo? = null
        for (i in 0 until arr.length()) {
            val item = arr.getJSONObject(i)
            if (item.optString("type") != "file") continue
            val name = item.optString("name")
            val m = NAME.matchEntire(name) ?: continue
            val code = m.groupValues[1].toIntOrNull() ?: continue
            if (best == null || code > best.versionCode) {
                best = UpdateInfo(code, name, item.optString("download_url", RAW_BASE + name), item.optLong("size", 0))
            }
        }
        return best
    }

    /** Verifies package name, signature chain and strictly higher versionCode before install. */
    fun verifyCandidate(context: Context, apk: File): VerificationResult {
        val pm = context.packageManager
        val self = pm.getPackageInfo(context.packageName, signatureFlags())
        val candidate = pm.getPackageArchiveInfo(apk.absolutePath, signatureFlags() or PackageManager.GET_META_DATA)
            ?: return VerificationResult(false, "The downloaded file is not a readable APK.")
        if (candidate.packageName != self.packageName) {
            return VerificationResult(false, "Package mismatch: expected ${self.packageName}, found ${candidate.packageName}.")
        }
        val currentCerts = certificates(self).map { sha256(it) }.toSet()
        val candidateCerts = certificates(candidate).map { sha256(it) }.toSet()
        if (currentCerts.isEmpty() || candidateCerts.isEmpty() || currentCerts != candidateCerts) {
            return VerificationResult(false,
                "Signing certificate mismatch. This APK was not signed with the key that installed Meridian. " +
                "Your data is safe; export a backup before considering any change of installation.")
        }
        val candidateCode = versionCodeOf(candidate)
        if (candidateCode <= versionCodeOf(self)) {
            return VerificationResult(false,
                "This APK is version ${candidateCode}, not newer than the installed version ${versionCodeOf(self)}.")
        }
        return VerificationResult(true, "Verified ${candidate.packageName}, version $candidateCode, matching signature.")
    }

    /** Direct HTTPS download with size cap; used by the in-app updater for predictable verification. */
    fun downloadDirect(context: Context, info: UpdateInfo, onProgress: ((Int) -> Unit)? = null): File {
        val url = URL(info.downloadUrl.replace("github.com/", "raw.githubusercontent.com/").replace("/blob/", "/"))
        val conn = url.openConnection() as HttpURLConnection
        conn.connectTimeout = 8_000
        conn.readTimeout = 20_000
        conn.setRequestProperty("User-Agent", "Meridian-Updater")
        if (conn.responseCode != 200) throw IllegalStateException("HTTP ${conn.responseCode}")
        val total = conn.contentLengthLong
        val out = File(context.cacheDir, "updates/${info.fileName}").apply { parentFile?.mkdirs() }
        conn.inputStream.use { input ->
            out.outputStream().use { output ->
                val buf = ByteArray(16 * 1024)
                var read: Long = 0
                var n: Int
                while (input.read(buf).also { n = it } != -1) {
                    read += n
                    if (read > 95L * 1024 * 1024) throw IllegalStateException("APK exceeds GitHub's 100 MB limit")
                    output.write(buf, 0, n)
                    if (total > 0) onProgress?.invoke((read * 100 / total).toInt())
                }
            }
        }
        return out
    }

    fun install(context: Context, apk: File) {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", apk)
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }

    private fun signatureFlags(): Int =
        if (Build.VERSION.SDK_INT >= 28) PackageManager.GET_SIGNING_CERTIFICATES else PackageManager.GET_SIGNATURES

    private fun versionCodeOf(info: PackageInfo): Long =
        if (Build.VERSION.SDK_INT >= 28) info.longVersionCode else @Suppress("DEPRECATION") info.versionCode.toLong()

    private fun certificates(info: PackageInfo): List<Signature> =
        if (Build.VERSION.SDK_INT >= 28) {
            val signing = info.signingInfo
            val primary = signing?.apkContentsSigners?.toList().orEmpty()
            val rotated = signing?.signingCertificateHistory?.toList().orEmpty()
            (primary + rotated).distinctBy { sha256(it) }
        } else @Suppress("DEPRECATION") info.signatures?.toList().orEmpty()

    private fun sha256(sig: Signature): String =
        MessageDigest.getInstance("SHA-256").digest(sig.toByteArray())
            .joinToString("") { "%02x".format(it) }.uppercase(Locale.ROOT)
}
