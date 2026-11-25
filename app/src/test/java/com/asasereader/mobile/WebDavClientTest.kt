package com.asasereader.mobile

import com.asasereader.mobile.data.model.RestorePolicy
import com.asasereader.mobile.data.remote.WebDavClient
import com.asasereader.mobile.data.remote.WebDavException
import kotlinx.coroutines.test.runTest
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okio.Buffer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class WebDavClientTest {

    @get:Rule
    val tmpFolder = TemporaryFolder()

    private lateinit var server: MockWebServer
    private lateinit var client: WebDavClient

    @Before
    fun setup() {
        server = MockWebServer()
        server.start()
        client = WebDavClient()
    }

    @After
    fun teardown() {
        server.shutdown()
    }

    @Test
    fun normalizeDirUrlAppendsAsaseReader() {
        assertEquals(
            "https://dav.example.com/root/AsaseReader/",
            WebDavClient.normalizeDirUrl("https://dav.example.com/root/")
        )
        assertEquals(
            "https://dav.example.com/AsaseReader/",
            WebDavClient.normalizeDirUrl("https://dav.example.com/AsaseReader")
        )
        assertTrue(WebDavClient.isSafeBackupName("asase_backup_20260101_120000_ab12.zip"))
        assertFalse(WebDavClient.isSafeBackupName("../evil.zip"))
        assertFalse(WebDavClient.isSafeBackupName("other.zip"))
    }

    @Test
    fun testConnectionCreatesDirAndReadsManifest() = runTest {
        server.enqueue(MockResponse().setResponseCode(404)) // PROPFIND -> 404
        server.enqueue(MockResponse().setResponseCode(201)) // MKCOL -> 201
        server.enqueue(
            MockResponse().setResponseCode(200).setBody(
                """{"filename":"asase_backup_20260101_120000_abcd.zip","created_at":"2026-01-01T12:00:00+08:00","size":123,"files":2}"""
            )
        )

        val baseUrl = server.url("/dav").toString()
        val res = client.testConnection(baseUrl, "user", "pass")
        assertTrue(res.dirUrl.endsWith("/AsaseReader/"))
        assertNotNull(res.latest)
        assertEquals("asase_backup_20260101_120000_abcd.zip", res.latest?.filename)
    }

    @Test
    fun downloadAndRestoreRespectsBackupAndClearPolicies() = runTest {
        val zipBytes = createZip(
            mapOf(
                "library.json" to """{"version":2,"chapters":[],"works":[]}""".toByteArray()
            )
        )
        val manifest = """{"filename":"asase_backup_20260101_120000_abcd.zip","created_at":"2026-01-01","size":${zipBytes.size},"files":1}"""

        val root = tmpFolder.newFolder("app")
        val shelfDir = File(root, "shelf").apply { mkdirs() }
        File(shelfDir, "old.txt").writeText("old")
        val tmpDir = File(root, "tmp")

        // Policy 1: BACKUP_BEFORE_PULL
        server.enqueue(MockResponse().setResponseCode(207))
        server.enqueue(MockResponse().setResponseCode(200).setBody(manifest))
        server.enqueue(MockResponse().setResponseCode(200).setBody(Buffer().write(zipBytes)))

        val res1 = client.downloadAndRestore(
            server.url("/dav").toString(),
            "u",
            "p",
            shelfDir,
            tmpDir,
            RestorePolicy.BACKUP_BEFORE_PULL
        )
        assertNotNull(res1.backupDir)
        assertTrue(res1.backupDir!!.exists())
        assertTrue(File(shelfDir, "library.json").isFile)
        assertFalse(File(shelfDir, "old.txt").exists())

        // Policy 2: CLEAR_AND_PULL
        server.enqueue(MockResponse().setResponseCode(207))
        server.enqueue(MockResponse().setResponseCode(200).setBody(manifest))
        server.enqueue(MockResponse().setResponseCode(200).setBody(Buffer().write(zipBytes)))

        val res2 = client.downloadAndRestore(
            server.url("/dav").toString(),
            "u",
            "p",
            shelfDir,
            tmpDir,
            RestorePolicy.CLEAR_AND_PULL
        )
        assertEquals(null, res2.backupDir)
        assertTrue(File(shelfDir, "library.json").isFile)
    }

    @Test(expected = WebDavException::class)
    fun downloadAndRestoreRejectsZipSlip() = runTest {
        val badZip = createZip(mapOf("../escape.txt" to "bad".toByteArray()))
        val manifest = """{"filename":"asase_backup_20260101_120000_abcd.zip","created_at":"2026-01-01","size":${badZip.size},"files":1}"""

        server.enqueue(MockResponse().setResponseCode(207))
        server.enqueue(MockResponse().setResponseCode(200).setBody(manifest))
        server.enqueue(MockResponse().setResponseCode(200).setBody(Buffer().write(badZip)))

        val root = tmpFolder.newFolder("app_slip")
        client.downloadAndRestore(
            server.url("/dav").toString(),
            "u",
            "p",
            File(root, "shelf"),
            File(root, "tmp"),
            RestorePolicy.CLEAR_AND_PULL
        )
    }

    private fun createZip(entries: Map<String, ByteArray>): ByteArray {
        val baos = ByteArrayOutputStream()
        ZipOutputStream(baos).use { zos ->
            for ((name, bytes) in entries) {
                zos.putNextEntry(ZipEntry(name))
                zos.write(bytes)
                zos.closeEntry()
            }
        }
        return baos.toByteArray()
    }
}
