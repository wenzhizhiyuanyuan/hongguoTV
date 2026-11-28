package com.hongguotv.nativeapp

import android.net.Uri
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [23])
class PublicUpdateFilesTest {
    @Test fun expiryDeletesOnlyRecordedOldFiles() {
        val context = RuntimeEnvironment.getApplication()
        val prefs = context.getSharedPreferences("public_update_files", 0)
        val old = File(context.cacheDir, "expired.zip").apply { writeText("zip") }
        val fresh = File(context.cacheDir, "fresh.apk").apply { writeText("apk") }
        val unrelated = File(context.cacheDir, "other.zip").apply { writeText("keep") }
        prefs.edit().clear().putString("zip", Uri.fromFile(old).toString())
            .putLong("zip_at", System.currentTimeMillis() - 25 * 60 * 60 * 1000L)
            .putString("apk", Uri.fromFile(fresh).toString()).putLong("apk_at", System.currentTimeMillis()).commit()
        PublicUpdateFiles.clean(context, false)
        assertFalse(old.exists())
        assertTrue(fresh.exists())
        assertTrue(unrelated.exists())
        PublicUpdateFiles.clean(context, true)
        assertFalse(fresh.exists())
        assertTrue(unrelated.exists())
        unrelated.delete()
    }
}
