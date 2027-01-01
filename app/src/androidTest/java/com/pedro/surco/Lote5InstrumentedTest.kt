package com.pedro.surco

import android.graphics.Bitmap
import android.graphics.Color
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.pedro.surco.data.ArtStore
import com.pedro.surco.data.LibraryRepository
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.ByteArrayOutputStream
import java.io.File

@RunWith(AndroidJUnit4::class)
class Lote5InstrumentedTest {

    @Test
    fun mainActivityResumes() {
        // Sin close(): la actividad es singleTask y ya puede estar viva de una sesión
        // anterior del emulador; cerrarla aquí dejaba el escenario colgado.
        val scenario = ActivityScenario.launch(MainActivity::class.java)
        scenario.onActivity { activity ->
            assertEquals("com.pedro.surco.debug", activity.packageName)
            assertEquals(
                androidx.lifecycle.Lifecycle.State.RESUMED,
                activity.lifecycle.currentState,
            )
        }
    }

    @Test
    fun artStoreSavesJpegAtomically() {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val bitmap = Bitmap.createBitmap(64, 48, Bitmap.Config.ARGB_8888)
        bitmap.eraseColor(Color.rgb(190, 90, 40))
        val bytes = ByteArrayOutputStream().also {
            bitmap.compress(Bitmap.CompressFormat.JPEG, 90, it)
        }.toByteArray()
        bitmap.recycle()

        val saved = ArtStore.saveArtwork(context, "lote5_test", bytes, 72)
        assertNotNull(saved)
        val file = File(saved!!)
        assertTrue(file.isFile)
        assertTrue(file.length() > 0)
        val leftovers = ArtStore.artDir(context).listFiles()
            ?.filter { it.name.contains(".tmp-") }
            .orEmpty()
        assertTrue("quedan temporales: $leftovers", leftovers.isEmpty())
        file.delete()
    }

    @Test
    fun libraryRestoreValidatesBeforeApplying() {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val repository = LibraryRepository(context)
        repository.loadIfNeeded()
        val exported = repository.exportCollectionsJson()

        // Un JSON ilegible no valida y no toca el estado.
        assertFalse(repository.canRestoreCollectionsJson("no es json", null))
        assertFalse(repository.restoreCollectionsJson("no es json", null))
        assertEquals(exported, repository.exportCollectionsJson())

        // La misma copia valida y restaura sobre sí misma sin perder el contenido.
        assertTrue(repository.canRestoreCollectionsJson(exported, null))
        assertTrue(repository.restoreCollectionsJson(exported, null))
        assertTrue(repository.exportCollectionsJson().contains("customCovers"))
    }
}
