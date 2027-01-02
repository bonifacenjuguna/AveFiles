package app.avefiles.data

import app.avefiles.core.FileNames
import app.avefiles.core.ZipItem
import net.sf.sevenzipjbinding.*
import net.sf.sevenzipjbinding.impl.RandomAccessFileInStream
import java.io.File
import java.io.IOException
import java.io.OutputStream
import java.io.RandomAccessFile

/** Reading RAR, including RAR5, through 7-Zip. RAR files can be opened but not made. */
object Rar {
    fun handles(path: String) = path.endsWith(".rar", ignoreCase = true)

    private fun <T> open(file: File, password: CharArray?, use: (IInArchive) -> T): T =
        RandomAccessFile(file, "r").use { raw ->
            val archive = SevenZip.openInArchive(null, RandomAccessFileInStream(raw), password?.concatToString() ?: "")
            try { use(archive) } finally { archive.close() }
        }

    private fun IInArchive.name(at: Int) = (getProperty(at, PropID.PATH) as? String).orEmpty().replace('\\', '/')
    private fun IInArchive.size(at: Int) = (getProperty(at, PropID.SIZE) as? Long) ?: 0L
    private fun IInArchive.folder(at: Int) = getProperty(at, PropID.IS_FOLDER) == true
    private fun IInArchive.secret(at: Int) = getProperty(at, PropID.ENCRYPTED) == true

    fun list(file: File): List<ZipItem> = open(file, null) { a ->
        (0 until a.numberOfItems).map { ZipItem(a.name(it), a.size(it), a.folder(it)) }
    }

    /** An archive that will not even open without a password may have hidden names. */
    fun locked(file: File): Boolean = runCatching { open(file, null) { a -> (0 until a.numberOfItems).any { a.secret(it) } } }.getOrDefault(true)

    fun accepts(file: File, password: CharArray): Boolean = runCatching {
        open(file, password) { a ->
            val small = (0 until a.numberOfItems).filter { !a.folder(it) && a.secret(it) }.minByOrNull { a.size(it) }
            var right = true
            if (small != null) a.extract(intArrayOf(small), true, object : Callback(password) {
                override fun setOperationResult(result: ExtractOperationResult) { right = result == ExtractOperationResult.OK }
            })
            right
        }
    }.getOrDefault(false)

    private open class Callback(private val password: CharArray?) : IArchiveExtractCallback, ICryptoGetTextPassword {
        override fun getStream(index: Int, mode: ExtractAskMode): ISequentialOutStream? = null
        override fun prepareOperation(mode: ExtractAskMode) = Unit
        override fun setOperationResult(result: ExtractOperationResult) = Unit
        override fun setTotal(total: Long) = Unit
        override fun setCompleted(done: Long) = Unit
        override fun cryptoGetTextPassword() = password?.concatToString() ?: ""
    }

    /** Unpacks into a new folder and never overwrites. A failed or cancelled run leaves nothing behind. */
    fun extract(file: File, cancelled: () -> Boolean, progress: (Float) -> Unit, unnamed: String, password: CharArray?, into: File?): List<File> =
        open(file, password) { a ->
            val parent = into ?: file.absoluteFile.parentFile ?: throw IOException("No parent folder")
            val total = (0 until a.numberOfItems).sumOf { a.size(it) }.coerceAtLeast(1L)
            if (total > parent.usableSpace) throw IOException("Not enough space")
            val target = FileNames.free(parent, file.name.substringBeforeLast('.').ifEmpty { unnamed }, true)
            if (!target.mkdirs()) throw IOException("Cannot create folder")
            val root = target.canonicalPath + File.separator
            val made = mutableListOf<File>()
            var out: OutputStream? = null
            var written = 0L
            var failed = false
            var finished = false
            try {
                a.extract(null, false, object : Callback(password) {
                    override fun getStream(index: Int, mode: ExtractAskMode): ISequentialOutStream? {
                        out?.close()
                        out = null
                        if (cancelled()) throw SevenZipException("Cancelled")
                        var to = File(target, a.name(index))
                        if (!(to.canonicalPath + File.separator).startsWith(root)) throw SevenZipException("Unsafe entry")
                        if (a.folder(index)) { to.mkdirs(); return null }
                        to.parentFile?.mkdirs()
                        if (to.exists()) to = FileNames.free(to.parentFile ?: target, to.name, false)
                        val stream = to.outputStream()
                        out = stream
                        made += to
                        return ISequentialOutStream { data ->
                            if (cancelled()) throw SevenZipException("Cancelled")
                            stream.write(data)
                            written += data.size
                            progress((written.toFloat() / total).coerceAtMost(1f))
                            data.size
                        }
                    }

                    override fun setOperationResult(result: ExtractOperationResult) {
                        if (result != ExtractOperationResult.OK) failed = true
                    }
                })
                out?.close()
                if (failed) throw IOException("Damaged archive or wrong password")
                finished = !cancelled()
                if (finished) made else emptyList()
            } finally {
                out?.close()
                if (!finished) target.deleteRecursively()
            }
        }
}
