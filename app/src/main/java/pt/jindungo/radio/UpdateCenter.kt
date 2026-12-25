package pt.jindungo.radio

import android.app.Activity
import android.app.AlertDialog
import android.content.ClipData
import android.content.Intent
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import androidx.core.content.FileProvider
import org.json.JSONObject
import java.io.File
import java.io.InputStream
import java.net.URI
import java.security.MessageDigest
import java.util.concurrent.Executors
import javax.net.ssl.HttpsURLConnection

/**
 * User-initiated only. No private GitHub tokens, debug downgrade or silent installation.
 * The current installed signer is the trust anchor. Android's installer independently
 * verifies the APK signature and replacement eligibility before installing.
 */
@Suppress("DEPRECATION")
class UpdateCenter(private val activity: Activity) {
    companion object {
        const val PICK_APK = 91
        const val ALLOW_INSTALL = 92
    }
    private val executor = Executors.newSingleThreadExecutor()
    private val pm get() = activity.packageManager
    private var busy = false
    private var closed = false
    private var pending: File? = null
    private var progress: AlertDialog? = null
    private val directory get() = File(activity.cacheDir,"updates").apply { mkdirs() }
    private val flags get() = if(Build.VERSION.SDK_INT >= 28) PackageManager.GET_SIGNING_CERTIFICATES else PackageManager.GET_SIGNATURES
    private fun installed(): PackageInfo = pm.getPackageInfo(activity.packageName,flags)
    private fun version(p: PackageInfo): Long = if(Build.VERSION.SDK_INT >= 28) p.longVersionCode else p.versionCode.toLong()
    private fun signers(p: PackageInfo): Set<String> =
        (if(Build.VERSION.SDK_INT >= 28) p.signingInfo?.apkContentsSigners else p.signatures)
            ?.map { hex(MessageDigest.getInstance("SHA-256").digest(it.toByteArray())) }?.toSet().orEmpty()
    private fun hex(bytes: ByteArray) = bytes.joinToString("") { "%02x".format(it.toInt() and 255) }
    private fun verify(file: File, expectedVersion: String? = null): String {
        check(file.isFile && file.length() in 1..UpdateRelease.MAX_APK)
        val existing = installed()
        val candidate = requireNotNull(pm.getPackageArchiveInfo(file.absolutePath,flags))
        check(candidate.packageName == activity.packageName)
        check(version(candidate) > version(existing))
        check(expectedVersion == null || candidate.versionName == expectedVersion)
        val trusted = signers(existing)
        check(trusted.isNotEmpty() && signers(candidate) == trusted)
        return candidate.versionName ?: version(candidate).toString()
    }

    fun show() {
        if(busy || closed) return
        val current = installed().versionName.orEmpty()
        AlertDialog.Builder(activity).setTitle(R.string.update_title)
            .setMessage(activity.getString(R.string.update_current,current) + "\n\n" + activity.getString(R.string.update_parked))
            .setPositiveButton(R.string.update_check) { _,_ -> checkOnline(current) }
            .setNeutralButton(R.string.update_local) { _,_ ->
                activity.startActivityForResult(Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                    type = "*/*"; addCategory(Intent.CATEGORY_OPENABLE)
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }, PICK_APK)
            }
            .setNegativeButton(android.R.string.cancel,null).show()
    }

    private fun connection(url: String): HttpsURLConnection {
        val uri = URI(url)
        check(uri.scheme == "https" && uri.userInfo == null && (uri.port == -1 || uri.port == 443))
        check(uri.host in setOf("api.github.com","github.com","release-assets.githubusercontent.com","objects.githubusercontent.com","github-releases.githubusercontent.com"))
        return (uri.toURL().openConnection() as HttpsURLConnection).apply {
            instanceFollowRedirects = false
            connectTimeout = 10000; readTimeout = 20000; useCaches = false
            setRequestProperty("User-Agent","RadioJindungo-Update")
        }
    }

    private fun checkOnline(current: String) {
        runTask(R.string.update_check, {
            val c = connection(UpdateRelease.API)
            try {
                c.setRequestProperty("Accept","application/vnd.github+json")
                when(c.responseCode) {
                    404 -> null
                    200 -> {
                        val raw = c.inputStream.use { input ->
                            val out = java.io.ByteArrayOutputStream()
                            copy(input,out,2L * 1024 * 1024)
                            out.toString("UTF-8")
                        }
                        UpdateRelease.parse(JSONObject(raw),current)
                    }
                    else -> error("GitHub release check failed")
                }
            } finally { c.disconnect() }
        }) { candidate ->
            if(candidate == null) message(R.string.update_none)
            else AlertDialog.Builder(activity).setTitle(activity.getString(R.string.update_available,candidate.version))
                .setMessage(candidate.notes.ifBlank { activity.getString(R.string.update_parked) })
                .setPositiveButton(R.string.update_download) { _,_ -> download(candidate) }
                .setNegativeButton(android.R.string.cancel,null).show()
        }
    }

    private fun copy(input: InputStream, output: java.io.OutputStream, limit: Long, digest: MessageDigest? = null): Long {
        val buffer = ByteArray(32768)
        var total = 0L
        while(true) {
            check(!Thread.currentThread().isInterrupted)
            val n = input.read(buffer)
            if(n < 0) break
            total += n
            check(total <= limit)
            digest?.update(buffer,0,n)
            output.write(buffer,0,n)
        }
        return total
    }

    private fun download(candidate: UpdateRelease.Candidate) {
        runTask(R.string.update_download, {
            val file = File.createTempFile("RadioJindungo-",".apk",directory)
            try {
                var url = candidate.url
                var complete = false
                for(attempt in 0..4) {
                    val c = connection(url)
                    try {
                        when(c.responseCode) {
                            301,302,303,307,308 -> {
                                val location = requireNotNull(c.getHeaderField("Location"))
                                url = URI(url).resolve(location).toString()
                            }
                            200 -> {
                                val digest = MessageDigest.getInstance("SHA-256")
                                val size = c.inputStream.use { input -> file.outputStream().use { output -> copy(input,output,candidate.bytes,digest) } }
                                check(size == candidate.bytes && hex(digest.digest()) == candidate.sha256)
                                complete = true
                            }
                            else -> error("APK download failed")
                        }
                    } finally { c.disconnect() }
                    if(complete) break
                }
                check(complete)
                val verified = verify(file,candidate.version)
                file to verified
            } catch(e: Exception) { file.delete(); throw e }
        }) { (file,verified) -> offerInstall(file,verified) }
    }

    fun handleResult(request: Int, result: Int, data: Intent?): Boolean {
        if(request == PICK_APK) {
            if(result == Activity.RESULT_OK && data?.data != null) {
                val uri = requireNotNull(data.data)
                runTask(R.string.update_verify, {
                    val file = File.createTempFile("RadioJindungo-",".apk",directory)
                    try {
                        require(uri.scheme == "content")
                        requireNotNull(activity.contentResolver.openInputStream(uri)).use { input ->
                            file.outputStream().use { output -> copy(input,output,UpdateRelease.MAX_APK) }
                        }
                        file to verify(file)
                    } catch(e: Exception) { file.delete(); throw e }
                }) { (file,verified) -> offerInstall(file,verified) }
            }
            return true
        }
        if(request == ALLOW_INSTALL) {
            val file = pending ?: return true
            if(Build.VERSION.SDK_INT < 26 || pm.canRequestPackageInstalls()) openInstaller(file)
            else message(R.string.update_permission)
            return true
        }
        return false
    }

    private fun offerInstall(file: File, version: String) {
        pending?.takeIf { it != file }?.delete()
        pending = file
        AlertDialog.Builder(activity).setTitle(activity.getString(R.string.update_available,version))
            .setMessage(R.string.update_verified)
            .setPositiveButton(R.string.update_install) { _,_ -> openInstaller(file) }
            .setNegativeButton(android.R.string.cancel) { _,_ -> file.delete(); if(pending == file) pending = null }
            .show()
    }

    private fun openInstaller(file: File) {
        try {
            verify(file)
            if(Build.VERSION.SDK_INT >= 26 && !pm.canRequestPackageInstalls()) {
                pending = file
                activity.startActivityForResult(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,Uri.parse("package:" + activity.packageName)),ALLOW_INSTALL)
                return
            }
            val uri = FileProvider.getUriForFile(activity,activity.packageName + ".updates",file)
            activity.startActivity(Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri,"application/vnd.android.package-archive")
                clipData = ClipData.newRawUri("APK",uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            })
        } catch(_: Exception) { message(R.string.update_error) }
    }

    private fun message(id: Int) {
        if(!closed && !activity.isFinishing && !activity.isDestroyed)
            AlertDialog.Builder(activity).setTitle(R.string.update_title).setMessage(id)
                .setPositiveButton(android.R.string.ok,null).show()
    }

    private fun <T> runTask(label: Int, task: ()->T, done: (T)->Unit) {
        if(busy || closed) return
        busy = true
        progress = AlertDialog.Builder(activity).setTitle(R.string.update_title).setMessage(label).setCancelable(false).show()
        executor.execute {
            val result = runCatching(task)
            activity.runOnUiThread {
                busy = false
                if(closed || activity.isFinishing || activity.isDestroyed) return@runOnUiThread
                progress?.dismiss(); progress = null
                result.fold(done) { message(R.string.update_error) }
            }
        }
    }

    fun close() {
        closed = true
        progress?.dismiss(); progress = null
        executor.shutdownNow()
        // Don't delete a file while the Android installer may be reading it.
    }
}
