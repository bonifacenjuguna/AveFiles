package app.avefiles.core

import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class ApkTest {
    @get:Rule val folder = TemporaryFolder()

    private fun apk(name: String, vararg files: String): File = folder.newFile(name).also { file ->
        ZipOutputStream(file.outputStream()).use { zip ->
            files.forEach { zip.putNextEntry(ZipEntry(it)); zip.write(it.toByteArray()); zip.closeEntry() }
        }
    }

    @Test fun foldersComeFirstAndCountEverythingBelow() {
        val entries = Apk.entries(apk("a.apk", "classes.dex", "res/a/b.png", "res/c.xml", "AndroidManifest.xml"))
        val top = Apk.level(entries, "")
        assertEquals(listOf("res", "AndroidManifest.xml", "classes.dex"), top.map { it.name })
        assertEquals(2, top.first().files)
        assertEquals(listOf("a", "c.xml"), Apk.level(entries, "res").map { it.name })
    }

    @Test fun partsAndProcessorTypes() {
        val entries = Apk.entries(apk("a.apk", "classes.dex", "lib/arm64-v8a/x.so", "lib/armeabi-v7a/x.so", "assets/a", "resources.arsc"))
        assertEquals(listOf("arm64-v8a", "armeabi-v7a"), Apk.abis(entries))
        assertEquals(ApkPart.CODE, Apk.part("classes2.dex"))
        assertEquals(ApkPart.OTHER, Apk.part("META-INF/a.dex"))
        assertEquals(4, Apk.parts(entries).size)
    }

    @Test fun bundleHoldsEveryApkUnchanged() {
        val base = apk("base.apk", "classes.dex")
        val split = apk("split_config.en.apk", "resources.arsc")
        val target = folder.newFile("app.apks")
        Apk.bundle(listOf(base, split), target)
        assertEquals(listOf("base.apk", "split_config.en.apk"), Apk.entries(target).map { it.path })
        val out = folder.newFile("out.apk")
        Apk.extract(target, "base.apk", out)
        assertEquals(Apk.checksum(base), Apk.checksum(out))
    }

    @Test fun fingerprintsMatchHoweverWritten() {
        val print = Apk.fingerprint("abc".toByteArray())
        assertTrue(print.startsWith("BA:78:16:BF"))
        assertTrue(Apk.matches("SHA-256: " + print.replace(":", " ").lowercase(), print))
        assertFalse(Apk.matches("BA:78", print))
        assertFalse(Apk.matches("", ""))
    }

    @Test fun namesAreSafe() {
        assertEquals("_etc_passwd", Apk.safeName("../etc/passwd"))
        assertEquals("app", Apk.safeName("..."))
        assertEquals("क्लॉड_1.0", Apk.safeName("क्लॉड 1.0"))
    }
}
