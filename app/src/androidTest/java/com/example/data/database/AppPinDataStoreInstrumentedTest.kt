package com.example.data.database

import android.content.Context
import android.content.ContextWrapper
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.data.SovereignDataStore
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.util.UUID

@RunWith(AndroidJUnit4::class)
class AppPinDataStoreInstrumentedTest {

    @Test
    fun correctWrongAndFiveFailedAttemptsKeepExistingLockoutPolicy() = runBlocking {
        val baseContext = ApplicationProvider.getApplicationContext<Context>()
        val isolatedFiles = File(baseContext.cacheDir, "pin-datastore-test-${UUID.randomUUID()}/files")
        assertTrue(isolatedFiles.mkdirs())
        val context = object : ContextWrapper(baseContext) {
            override fun getApplicationContext(): Context = this
            override fun getFilesDir(): File = isolatedFiles
        }
        val store = SovereignDataStore(context)
        val testPin = "258369"

        try {
            store.disableAppPin()
            store.enableAppPin(testPin)

            assertTrue("The correct PIN should verify", store.verifyAppPin(testPin))
            assertEquals(0, store.appPinSettings.first().failedAttempts)

            assertFalse("A wrong PIN must not verify", store.verifyAppPin("000000"))
            assertEquals(1, store.appPinSettings.first().failedAttempts)

            repeat(4) {
                assertFalse("Wrong PIN attempt ${it + 2} must fail", store.verifyAppPin("000000"))
            }

            val locked = store.appPinSettings.first()
            assertEquals(5, locked.failedAttempts)
            assertTrue(locked.lockoutUntilMillis > System.currentTimeMillis())
            assertFalse("The correct PIN is also blocked during lockout", store.verifyAppPin(testPin))

            val stillLocked = store.appPinSettings.first()
            assertEquals(5, stillLocked.failedAttempts)
            assertTrue(stillLocked.lockoutUntilMillis > System.currentTimeMillis())
        } finally {
            store.disableAppPin()
            isolatedFiles.parentFile?.deleteRecursively()
        }
    }
}
