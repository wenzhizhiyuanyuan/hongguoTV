package com.hongguotv.nativeapp

import java.io.File
import java.nio.file.Files
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import org.junit.Assert.*
import org.junit.Test

class LocalUpdateArchiveTest {
    private fun archive(file: File, names: List<String>) {
        ZipOutputStream(file.outputStream()).use { zip ->
            names.forEach { name ->
                zip.putNextEntry(ZipEntry(name))
                zip.write(byteArrayOf(1, 2, 3))
                zip.closeEntry()
            }
        }
    }

    @Test fun extractsOnlyToFixedPathAndDeletesZip() {
        val dir = Files.createTempDirectory("local-update").toFile()
        try {
            val zip = File(dir, "update.zip")
            val apk = File(dir, "package.apk")
            archive(zip, listOf("../../outside.apk"))
            LocalUpdateArchive.extract(zip, apk)
            assertArrayEquals(byteArrayOf(1, 2, 3), apk.readBytes())
            assertFalse(zip.exists())
            assertEquals(listOf("package.apk"), dir.listFiles()!!.map { it.name })
        } finally { dir.deleteRecursively() }
    }

    @Test fun rejectsAmbiguousMissingAndMalformedArchivesAndCleansFiles() {
        val dir = Files.createTempDirectory("local-update").toFile()
        try {
            for (names in listOf(listOf("one.apk", "two.apk"), listOf("readme.txt"), emptyList())) {
                val zip = File(dir, "update.zip")
                val apk = File(dir, "package.apk")
                if (names.isEmpty()) zip.writeText("not a zip") else archive(zip, names)
                apk.writeText("stale")
                assertTrue(runCatching { LocalUpdateArchive.extract(zip, apk) }.isFailure)
                assertFalse(zip.exists())
                assertFalse(apk.exists())
            }
        } finally { dir.deleteRecursively() }
    }

    @Test fun rejectsOversizedUploadAndDeletesIt() {
        val dir = Files.createTempDirectory("local-update").toFile()
        try {
            val zip = File(dir, "update.zip")
            java.io.RandomAccessFile(zip, "rw").use { it.setLength(LocalUpdateArchive.MAX_ZIP_BYTES + 1) }
            assertTrue(runCatching { LocalUpdateArchive.extract(zip, File(dir, "package.apk")) }.isFailure)
            assertFalse(zip.exists())
        } finally { dir.deleteRecursively() }
    }
}
