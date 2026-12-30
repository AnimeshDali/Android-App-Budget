// Checks that the progress file is written over cleanly and read back whole.
// Input  is fabricated text and a file in a temporary folder.
// Output is a pass or a failure per case.
//
// Usage: gradle :app:test
package com.animeshdali.appbudget.data

import android.net.Uri
import androidx.test.ext.junit.runners.AndroidJUnit4
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
class ProgressFileTest {

    @get:Rule
    val folder = TemporaryFolder()

    private val app get() = RuntimeEnvironment.getApplication()

    @Test
    fun `a shorter text leaves nothing of a longer one behind`() {
        val file = Uri.fromFile(folder.newFile())
        val prefs = Prefs(app)
        prefs.setProgressFile(file.toString())
        for (text in listOf("a long line, à voix haute\n".repeat(2_000), "short\n")) {
            assertTrue(ProgressFile.save(app, prefs, text))
            assertEquals(text, ProgressFile.read(app, file))
        }
    }

    @Test
    fun `a file that is far too big is not read`() {
        val file = folder.newFile().apply { writeBytes(ByteArray(5_000_000)) }
        assertNull(ProgressFile.read(app, Uri.fromFile(file)))
    }

    // Before Android 10 the app cannot make a file by itself, and has to say so.
    @Test
    @Config(sdk = [28])
    fun `with nowhere to write it says so and does not stop the app`() {
        val gone = Uri.fromFile(File(folder.root, "no such folder/progress.txt"))
        assertNull(ProgressFile.read(app, gone))
        val prefs = Prefs(app)
        assertEquals(false, ProgressFile.save(app, prefs, "text"))
        prefs.setProgressFile(gone.toString())
        assertEquals(false, ProgressFile.save(app, prefs, "text"))
    }
}
