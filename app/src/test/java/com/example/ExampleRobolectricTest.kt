package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

    @Test
    fun `read app name and firestore database id from context`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        assertEquals("Karobar Manager", context.getString(R.string.app_name))
        val dbId = context.getString(R.string.firestore_database_id)
        assertEquals("ai-studio-android-karobarm-6bd65355-9fc3-4e6e-830c-85453ff4a71b", dbId)
    }
}
