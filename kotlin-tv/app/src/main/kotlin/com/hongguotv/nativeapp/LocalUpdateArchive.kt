// SPDX-License-Identifier: GPL-3.0-only
package com.hongguotv.nativeapp

import java.io.File
import java.util.zip.CRC32
import java.util.zip.ZipFile

/** Extract only one APK to a fixed private path; archive paths never become filesystem paths. */
internal object LocalUpdateArchive {
    const val MAX_ZIP_BYTES = 50L * 1024 * 1024
    const val MAX_APK_BYTES = 200L * 1024 * 1024

    fun extract(archive: File, apk: File) {
        try {
            require(archive.length() in 1..MAX_ZIP_BYTES) { "ZIP 大小需在 50 MB 以内" }
            ZipFile(archive).use { zip ->
                val entries = zip.entries()
                var candidate: java.util.zip.ZipEntry? = null
                var count = 0
                while (entries.hasMoreElements()) {
                    val entry = entries.nextElement()
                    require(++count <= 1024) { "ZIP 内文件过多" }
                    if (!entry.isDirectory && entry.name.endsWith(".apk", ignoreCase = true)) {
                        require(candidate == null) { "ZIP 中只能包含一个 APK" }
                        candidate = entry
                    }
                }
                val entry = candidate ?: error("ZIP 中未找到 APK，请将安装包压缩为 ZIP 后上传")
                require(entry.size in 1..MAX_APK_BYTES) { "解压后的 APK 不能超过 200 MB" }
                check(apk.parentFile!!.usableSpace > entry.size + 16L * 1024 * 1024) { "电视存储空间不足，无法解压" }
                val crc = CRC32()
                var total = 0L
                zip.getInputStream(entry).use { input ->
                    apk.outputStream().use { output ->
                        val buffer = ByteArray(32768)
                        while (true) {
                            val read = input.read(buffer)
                            if (read < 0) break
                            total += read
                            require(total <= MAX_APK_BYTES && total <= entry.size) { "APK 解压大小异常" }
                            output.write(buffer, 0, read)
                            crc.update(buffer, 0, read)
                        }
                    }
                }
                require(total == entry.size && crc.value == entry.crc) { "ZIP 内容损坏，请重新上传" }
            }
        } catch (e: Exception) {
            apk.delete()
            throw e
        } finally {
            archive.delete()
        }
    }
}
