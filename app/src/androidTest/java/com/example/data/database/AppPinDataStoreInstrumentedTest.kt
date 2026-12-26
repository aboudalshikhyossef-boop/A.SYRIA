package com.example.data.database

import android.content.Context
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

@RunWith(AndroidJUnit4::class)
class AppPinDataStoreInstrumentedTest {

    @Test
    fun correctWrongAndFiveFailedAttemptsKeepExistingLockoutPolicy() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val store = SovereignDataStore(context)
        val testPin = "258369"

        store.disableAppPin()
        try {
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
        }
    }
}
