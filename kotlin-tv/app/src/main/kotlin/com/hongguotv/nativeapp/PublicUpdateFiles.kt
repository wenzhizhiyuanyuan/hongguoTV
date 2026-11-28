// SPDX-License-Identifier: GPL-3.0-only
package com.hongguotv.nativeapp

import android.Manifest
import android.app.Activity
import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.ContentValues
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import java.io.File
import java.io.IOException

/** Only owns the two update files it creates; never scans/deletes unrelated Downloads. */
internal object PublicUpdateFiles {
    private const val TTL = 24 * 60 * 60 * 1000L
    private const val JOB_ID = 47832
    private fun prefs(context: Context) = context.getSharedPreferences("public_update_files", 0)

    fun hasPermission(activity: Activity): Boolean = Build.VERSION.SDK_INT >= 29 ||
        Build.VERSION.SDK_INT < 23 || activity.checkSelfPermission(Manifest.permission.WRITE_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED

    fun requestPermission(activity: Activity) {
        if (Build.VERSION.SDK_INT in 23..28) activity.requestPermissions(arrayOf(Manifest.permission.WRITE_EXTERNAL_STORAGE), JOB_ID)
    }

    @Suppress("DEPRECATION")
    fun publish(context: Context, source: File, extension: String) {
        require(extension in listOf("zip", "apk"))
        remove(context, extension)
        check(!prefs(context).contains(extension)) { "无法清理旧更新文件，请检查下载目录权限" }
        val name = "${context.packageName}-update.$extension"
        val uri: Uri
        if (Build.VERSION.SDK_INT >= 29) {
            val values = ContentValues().apply {
                put(MediaStore.Downloads.DISPLAY_NAME, name)
                put(MediaStore.Downloads.MIME_TYPE, if (extension == "zip") "application/zip" else "application/vnd.android.package-archive")
                put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/hongguoTV")
                put(MediaStore.Downloads.IS_PENDING, 1)
            }
            uri = context.contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                ?: throw IOException("无法创建 Downloads 更新文件")
        } else {
            val dir = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), "hongguoTV")
            check(dir.isDirectory || dir.mkdirs()) { "无法创建 Downloads/hongguoTV，请允许存储权限" }
            val destination = File(dir, name)
            // Do not overwrite a file that is not recorded as ours.
            check(destination.createNewFile()) { "Downloads 中存在同名文件，请先移走后重试" }
            uri = Uri.fromFile(destination)
        }
        prefs(context).edit().putString(extension, uri.toString()).putLong("${extension}_at", System.currentTimeMillis()).commit()
        try {
            val output = if (uri.scheme == "file") File(uri.path!!).outputStream()
                else context.contentResolver.openOutputStream(uri, "w") ?: throw IOException("无法写入 Downloads")
            output.use { out -> source.inputStream().use { it.copyTo(out) } }
            if (Build.VERSION.SDK_INT >= 29) context.contentResolver.update(uri, ContentValues().apply {
                put(MediaStore.Downloads.IS_PENDING, 0)
            }, null, null)
        } catch (e: Exception) {
            remove(context, extension)
            throw e
        }
    }

    fun remove(context: Context, extension: String) {
        val saved = prefs(context).getString(extension, null) ?: return
        val removed = runCatching {
            val uri = Uri.parse(saved)
            if (uri.scheme == "file") File(uri.path!!).let { !it.exists() || it.delete() }
            else { context.contentResolver.delete(uri, null, null); true }
        }.getOrDefault(false)
        if (removed) prefs(context).edit().remove(extension).remove("${extension}_at").commit()
    }

    fun clean(context: Context, completed: Boolean) {
        for (extension in listOf("zip", "apk")) {
            if (completed || System.currentTimeMillis() - prefs(context).getLong("${extension}_at", Long.MAX_VALUE) > TTL)
                remove(context, extension)
        }
    }

    fun schedule(context: Context) {
        val scheduler = context.getSystemService(Context.JOB_SCHEDULER_SERVICE) as JobScheduler
        if (scheduler.allPendingJobs.none { it.id == JOB_ID }) {
            scheduler.schedule(JobInfo.Builder(JOB_ID, ComponentName(context, UpdateFilesCleanupJob::class.java))
                .setPeriodic(6 * 60 * 60 * 1000L).setPersisted(true).build())
        }
    }
}

/** System-managed, persisted across reboot; execution time may be deferred by Android. */
class UpdateFilesCleanupJob : JobService() {
    override fun onStartJob(params: JobParameters): Boolean {
        Thread({
            try { LocalUpdateCleanup.clean(this) }
            finally { jobFinished(params, false) }
        }, "hongguotv-update-expiry").start()
        return true
    }
    override fun onStopJob(params: JobParameters) = true
}
