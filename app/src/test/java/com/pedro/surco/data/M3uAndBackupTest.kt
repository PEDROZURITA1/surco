package com.pedro.surco.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

class M3uAndBackupTest {

    // ---------------------------------------------------------------------
    // M3U
    // ---------------------------------------------------------------------

    @Test
    fun parseReadsExtinfRelativeAbsoluteWindowsAndFileUris() {
        val text = """
            #EXTM3U
            #EXTINF:215,Marea Baja - Marea baja
            Marea baja.flac
            #EXTINF:-1,Artista - Tema
            /sdcard/Music/Surco/Óxido y Miel/Óxido.flac
            C:\Music\Surco\Cartografía\Bolero.flac
            file:///sdcard/Music/Surco/Suite breve/Suite breve.flac
        """.trimIndent()
        val entries = M3u.parse(text, "/sdcard/Music/Surco")
        assertEquals(4, entries.size)

        assertEquals("/sdcard/Music/Surco/Marea baja.flac", entries[0].path)
        assertEquals("Marea Baja - Marea baja", entries[0].title)
        assertEquals(215L, entries[0].durationSec)

        assertEquals("/sdcard/Music/Surco/Óxido y Miel/Óxido.flac", entries[1].path)
        assertEquals("Artista - Tema", entries[1].title)
        assertNull(entries[1].durationSec)

        assertEquals("C:/Music/Surco/Cartografía/Bolero.flac", entries[2].path)
        assertNull(entries[2].title)
        assertNull(entries[2].durationSec)

        assertEquals("/sdcard/Music/Surco/Suite breve/Suite breve.flac", entries[3].path)

        val bom = M3u.parse("\uFEFF#EXTM3U\n#EXTINF:100\nsin titulo.flac\n#EXTINF:12,Con BOM\ntema.flac", "/m")
        assertEquals(2, bom.size)
        assertEquals("/m/sin titulo.flac", bom[0].path)
        assertEquals(100L, bom[0].durationSec)
        assertNull(bom[0].title)
        assertEquals("/m/tema.flac", bom[1].path)
        assertEquals("Con BOM", bom[1].title)
        assertEquals(12L, bom[1].durationSec)
    }

    @Test
    fun resolvePathHandlesBaseFoldersAndUriPrefixes() {
        assertEquals("/music/lista/tema.flac", M3u.resolvePath("tema.flac", "/music/lista"))
        assertEquals("/music/lista/sub/tema.flac", M3u.resolvePath("sub/tema.flac", "/music/lista/"))
        assertEquals("/music/lista/sub/tema.flac", M3u.resolvePath("sub\\tema.flac", "/music/lista"))
        assertEquals("/abs/tema.flac", M3u.resolvePath("/abs/tema.flac", "/base"))
        assertEquals("D:/Música/tema.flac", M3u.resolvePath("D:\\Música\\tema.flac", "/base"))
        assertEquals("/sdcard/a.flac", M3u.resolvePath("file:///sdcard/a.flac", null))
        assertEquals("tema.flac", M3u.resolvePath("tema.flac", null))
        assertEquals("tema.flac", M3u.resolvePath("tema.flac", ""))
    }

    @Test
    fun matchTracksPrefersExactPathThenFolderThenFileNameAndSkipsDuplicates() {
        val a = Track(
            id = "a",
            path = "/sdcard/Music/Surco/Cartografía/Marea baja.flac",
            folderPath = "/sdcard/Music/Surco/Cartografía",
            fileName = "Marea baja.flac",
            title = "Marea baja",
        )
        val e = Track(
            id = "e",
            path = "/storage/emulated/0/Music/Surco/Óxido y Miel/Óxido.flac",
            folderPath = "/storage/emulated/0/Music/Surco/Óxido y Miel",
            fileName = "Óxido.flac",
            title = "Óxido",
        )
        val f = Track(
            id = "f",
            path = "/storage/emulated/0/Music/Otro/Óxido.flac",
            folderPath = "/storage/emulated/0/Music/Otro",
            fileName = "Óxido.flac",
            title = "Óxido bis",
        )
        val d = Track(
            id = "d",
            path = "/sdcard/Music/Surco/Suite breve/Suite breve.flac",
            folderPath = "/sdcard/Music/Surco/Suite breve",
            fileName = "Suite breve.flac",
            title = "Suite breve",
        )
        val tracks = listOf(a, e, f, d)

        val entries = M3u.parse(
            buildString {
                appendLine("#EXTM3U")
                appendLine("/sdcard/Music/Surco/Cartografía/Marea baja.flac")
                appendLine("/sdcard/Music/Surco/Cartografía/Marea baja.flac")
                appendLine("/Music/Surco/Óxido y Miel/Óxido.flac")
                appendLine("D:\\Incoming\\Suite breve.flac")
                appendLine("/no/existe/Nada.flac")
            },
            null,
        )
        // La ruta duplicada no repite pista; «Óxido.flac» se decide por la carpeta final;
        // «Suite breve.flac» entra por nombre aunque la ruta venga de Windows.
        assertEquals(listOf("a", "e", "d"), M3u.matchTracks(entries, tracks).map { it.id })

        // Sin pista de carpeta que desempate, se queda el primer candidato por nombre.
        val ambiguous = M3u.parse("C:\\x\\Óxido.flac\n", null)
        assertEquals(listOf("e"), M3u.matchTracks(ambiguous, tracks).map { it.id })
    }

    @Test
    fun buildWritesRelativePathsAndRoundTripsThroughParseAndMatch() {
        val a = Track(
            id = "a",
            path = "/sdcard/Music/Surco/Cartografía/Marea baja.flac",
            folderPath = "/sdcard/Music/Surco/Cartografía",
            fileName = "Marea baja.flac",
            title = "Marea baja",
            artist = "Marea Baja",
            durationMs = 215_432L,
        )
        val b = Track(
            id = "b",
            path = "/otra/B.flac",
            fileName = "B.flac",
            title = "Título",
            artist = "Artista",
            durationMs = 61_000L,
        )
        val base = "/sdcard/Music/Surco"
        val built = M3u.build(listOf(a, b), base)
        assertEquals(
            "#EXTM3U\n" +
                "#EXTINF:215,Marea Baja - Marea baja\n" +
                "Cartografía/Marea baja.flac\n" +
                "#EXTINF:61,Artista - Título\n" +
                "/otra/B.flac\n",
            built,
        )
        val roundTrip = M3u.matchTracks(M3u.parse(built, base), listOf(a, b))
        assertEquals(listOf("a", "b"), roundTrip.map { it.id })

        // Sin carpeta base las rutas van tal cual, aunque cuelguen de la misma raíz.
        val absolute = M3u.build(listOf(a), null)
        assertEquals(
            "#EXTM3U\n#EXTINF:215,Marea Baja - Marea baja\n/sdcard/Music/Surco/Cartografía/Marea baja.flac\n",
            absolute,
        )
    }

    @Test
    fun reflowFlattenedRebuildsPlaylistPastedInOneLine() {
        val flat = "#EXTM3U #EXTINF:8,Marea Baja - Remota uno http://10.0.2.2:8765/Remota%20uno.flac " +
            "#EXTINF:7,https://radio.example/dos.flac"
        val entries = M3u.parse(M3u.reflowFlattened(flat), null)
        assertEquals(2, entries.size)
        assertEquals("http://10.0.2.2:8765/Remota%20uno.flac", entries[0].path)
        assertEquals("Marea Baja - Remota uno", entries[0].title)
        assertEquals("https://radio.example/dos.flac", entries[1].path)
        assertEquals(7L, entries[1].durationSec)

        // Sin #EXTINF también se separan los enlaces detrás de la cabecera.
        val bare = M3u.parse(M3u.reflowFlattened("#EXTM3U http://host/a.flac https://host/b.flac"), null)
        assertEquals(listOf("http://host/a.flac", "https://host/b.flac"), bare.map { it.path })

        // Un enlace normal o una lista con saltos quedan intactos.
        assertEquals("https://host/a.flac", M3u.reflowFlattened("https://host/a.flac"))
        val multiline = "#EXTM3U\n#EXTINF:5,Uno\nhttp://host/a.flac\n"
        assertEquals(multiline, M3u.reflowFlattened(multiline))
    }

    @Test
    fun reflowFlattenedFixesPartialLinesWithoutBreakingExtinfTitles() {
        val mixed = "#EXTM3U\n" +
            "#EXTINF:8,Tema con http://ejemplo en el titulo\n" +
            "http://host/uno.flac http://host/dos.flac\n" +
            "#EXTM3U #EXTINF:5,Dos\n" +
            "http://host/tres.flac"
        val entries = M3u.parse(M3u.reflowFlattened(mixed), null)
        assertEquals(3, entries.size)
        assertEquals("http://host/uno.flac", entries[0].path)
        assertEquals("Tema con http://ejemplo en el titulo", entries[0].title)
        assertEquals("http://host/dos.flac", entries[1].path)
        assertEquals("http://host/tres.flac", entries[2].path)
        assertEquals("Dos", entries[2].title)
        assertEquals(5L, entries[2].durationSec)

        // Cabecera pegada a #EXTINF sin espacio intermedio.
        val glued = M3u.parse(M3u.reflowFlattened("#EXTM3U#EXTINF:4,Cuatro\nhttp://host/cuatro.flac"), null)
        assertEquals(listOf("http://host/cuatro.flac"), glued.map { it.path })
        assertEquals("Cuatro", glued[0].title)
        assertEquals(4L, glued[0].durationSec)

        // Una lista normal con un título que contiene un enlace no se toca.
        val normal = "#EXTM3U\n#EXTINF:12,Mix http://ejemplo/portada\nCancion.flac\n"
        assertEquals(normal, M3u.reflowFlattened(normal))
        assertEquals("solo texto", M3u.reflowFlattened("solo texto"))

        // Línea suelta con el enlace pegado tras la coma de #EXTINF.
        val inline = M3u.parse(M3u.reflowFlattened("#EXTM3U\n#EXTINF:7,https://host/siete.flac"), null)
        assertEquals("https://host/siete.flac", inline.single().path)
        assertEquals(7L, inline.single().durationSec)
        assertNull(inline.single().title)
    }

    @Test
    fun oldDownloadEntriesWithoutPlaylistFieldDefaultToAudio() {
        val json = "{\"id\":1,\"title\":\"a.flac\",\"status\":8,\"downloadedBytes\":1,\"totalBytes\":1," +
            "\"localUri\":null,\"reason\":0,\"uri\":\"http://host/a.flac\"}"
        val entry = com.google.gson.Gson().fromJson(json, DownloadEntry::class.java)
        assertFalse(entry.playlist)
        assertEquals("a.flac", entry.title)
    }

    // ---------------------------------------------------------------------
    // Copia de seguridad
    // ---------------------------------------------------------------------

    @Test
    fun backupZipRoundTripsPayloadInSingleEntry() {
        val tracks = listOf(
            Track(
                id = "t1",
                path = "/m/Cartografía/Marea baja.flac",
                folderName = "Cartografía",
                fileName = "Marea baja.flac",
                title = "Marea baja",
                artist = "Marea Baja",
                durationMs = 215_000L,
            ),
            Track(
                id = "t2",
                path = "/m/Óxido y Miel/Óxido.flac",
                folderName = "Óxido y Miel",
                fileName = "Óxido.flac",
                title = "Óxido",
                artist = "Marea Baja",
                durationMs = 240_000L,
            ),
        )
        val payload = BackupManager.buildPayload(
            appVersion = "1.1.0",
            tracks = tracks,
            collectionsJson = "{\"playlists\":[]}",
            equalizerJson = "{\"current\":{}}",
            audioFxJson = null,
            settingsJson = "{\"uiScale\":1.0}",
            scrobbleJson = null,
        )
        assertEquals(1, payload.version)
        assertEquals("1.1.0", payload.appVersion)
        assertEquals(2, payload.tracks.size)
        assertEquals(BackupTrackRef("t1", "Marea baja.flac", "Cartografía", "Marea baja", "Marea Baja", 215_000L), payload.tracks[0])
        assertEquals(BackupTrackRef("t2", "Óxido.flac", "Óxido y Miel", "Óxido", "Marea Baja", 240_000L), payload.tracks[1])

        val out = ByteArrayOutputStream()
        BackupManager.writeZip(payload, out)
        val bytes = out.toByteArray()

        ZipInputStream(ByteArrayInputStream(bytes)).use { zip ->
            assertEquals(BackupManager.ENTRY_NAME, zip.nextEntry.name)
            assertNull(zip.nextEntry)
        }
        assertEquals(payload, BackupManager.readZip(ByteArrayInputStream(bytes)))
    }

    @Test
    fun readZipReturnsNullForGarbageOrForeignZip() {
        assertNull(BackupManager.readZip(ByteArrayInputStream("no es un zip".toByteArray())))
        val other = ByteArrayOutputStream()
        ZipOutputStream(other).use { zip ->
            zip.putNextEntry(ZipEntry("otro.txt"))
            zip.write("hola".toByteArray())
            zip.closeEntry()
        }
        assertNull(BackupManager.readZip(ByteArrayInputStream(other.toByteArray())))
    }

    @Test
    fun readZipRejectsPayloadOverEightMegabytes() {
        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { zip ->
            zip.putNextEntry(ZipEntry(BackupManager.ENTRY_NAME))
            val chunk = ByteArray(64 * 1024) { ' '.code.toByte() }
            // 129 × 64 KiB = 8,25 MiB, por encima del tope de 8 MiB.
            repeat(129) { zip.write(chunk) }
            zip.closeEntry()
        }
        assertNull(BackupManager.readZip(ByteArrayInputStream(out.toByteArray())))

        // Un JSON normal de pocos kilobytes sí se lee.
        val small = ByteArrayOutputStream()
        BackupManager.writeZip(
            BackupManager.buildPayload("1.2.0", emptyList(), "{}", null, null, null, null),
            small,
        )
        val parsed = BackupManager.readZip(ByteArrayInputStream(small.toByteArray()))
        assertEquals(1, parsed?.version)
    }

    @Test
    fun buildIdRemapMatchesByFolderFileUniqueNameAndMetadata() {
        val c1 = Track(
            id = "n1",
            path = "/n/Cartografía/Marea baja.flac",
            folderName = "Cartografía",
            fileName = "Marea baja.flac",
            title = "Marea baja",
            artist = "Marea Baja",
            durationMs = 215_000L,
        )
        val c2 = Track(
            id = "n2",
            path = "/n/Óxido y Miel/Óxido.flac",
            folderName = "Óxido y Miel",
            fileName = "Óxido.flac",
            title = "Óxido",
            artist = "Marea Baja",
            durationMs = 240_000L,
        )
        val c3 = Track(
            id = "n3",
            path = "/n/A/Tema.flac",
            folderName = "A",
            fileName = "Tema.flac",
            title = "Tema",
            artist = "X",
            durationMs = 100_000L,
        )
        val c4 = Track(
            id = "n4",
            path = "/n/B/Tema.flac",
            folderName = "B",
            fileName = "Tema.flac",
            title = "Tema",
            artist = "X",
            durationMs = 300_000L,
        )
        val c5 = Track(
            id = "n5",
            path = "/n/P/Doble.flac",
            folderName = "P",
            fileName = "Doble.flac",
            title = "Doble",
            artist = "X",
            durationMs = 90_000L,
        )
        val c6 = Track(
            id = "n6",
            path = "/n/Q/Doble.flac",
            folderName = "Q",
            fileName = "Doble.flac",
            title = "Doble",
            artist = "X",
            durationMs = 90_000L,
        )
        val c7 = Track(
            id = "n7",
            path = "/n/R/Lejos.flac",
            folderName = "R",
            fileName = "Lejos.flac",
            title = "Lejos",
            artist = "X",
            durationMs = 100_000L,
        )
        val c8 = Track(
            id = "n8",
            path = "/n/S/Lejos.flac",
            folderName = "S",
            fileName = "Lejos.flac",
            title = "Lejos",
            artist = "X",
            durationMs = 500_000L,
        )
        val c9 = Track(
            id = "n9",
            path = "/n/T/Norte.flac",
            folderName = "T",
            fileName = "Norte.flac",
            title = "Norte",
            artist = "X",
            durationMs = 70_000L,
        )
        val c10 = Track(
            id = "n10",
            path = "/n/U/Norte.flac",
            folderName = "U",
            fileName = "Norte.flac",
            title = "Norte",
            artist = "X",
            durationMs = 80_000L,
        )
        val current = listOf(c1, c2, c3, c4, c5, c6, c7, c8, c9, c10)

        val refs = listOf(
            // Misma carpeta y archivo, sin distinguir mayúsculas.
            BackupTrackRef("old1", "marea baja.flac", "CARTOGRAFÍA", "Marea baja", "Marea Baja", 215_000L),
            // Carpeta distinta, pero el nombre de archivo es único.
            BackupTrackRef("old2", "Óxido.flac", "Otra carpeta", "Óxido", "Marea Baja", 240_000L),
            // Archivo ambiguo: metadatos y duración a 1,999 s deciden n4.
            BackupTrackRef("old4", "tema.flac", "Z", "Tema", "X", 301_999L),
            // Archivo ambiguo: metadatos con otra caja y duración cercana deciden n3.
            BackupTrackRef("old3", "Tema.flac", "Z", "TEMA", "x", 100_500L),
            // Archivo y metadatos ambiguos, pero la duración se aleja más de 2 s: sin coincidencia.
            BackupTrackRef("old5", "Lejos.flac", "Z", "Lejos", "X", 110_000L),
            // Nombre, título, artista y duración idénticos en dos pistas: no se adivina.
            BackupTrackRef("old6", "Doble.flac", "R", "Doble", "X", 90_000L),
            // Repite carpeta y archivo de old1: n1 ya está usado y no se asigna dos veces.
            BackupTrackRef("old7", "Marea baja.flac", "Cartografía", "Marea baja", "Marea Baja", 215_000L),
            // Archivo compartido con c10 y carpeta en minúsculas: manda la carpeta aunque la duración no cuadre.
            BackupTrackRef("old8", "Norte.flac", "t", "Norte", "X", 999_000L),
        )

        val remap = BackupManager.buildIdRemap(refs, current)
        assertEquals(5, remap.size)
        assertEquals("n1", remap["old1"])
        assertEquals("n2", remap["old2"])
        assertEquals("n3", remap["old3"])
        assertEquals("n4", remap["old4"])
        assertEquals("n9", remap["old8"])
        assertNull(remap["old5"])
        assertNull(remap["old6"])
        assertNull(remap["old7"])
        assertEquals(5, BackupManager.countMatched(refs, remap))
    }
}
