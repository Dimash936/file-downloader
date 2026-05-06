import java.net.HttpURLConnection
import java.net.URI
import java.nio.ByteBuffer
import java.nio.channels.FileChannel
import java.nio.file.Paths
import java.nio.file.StandardOpenOption.*
import java.util.concurrent.Executors

class Downloader(
    private val chunkSize: Long = 2 * 1024 * 1024L,
    private val threads: Int = 4
) {
    fun download(url: String, outputPath: String) {
        val size = fetchContentLength(url)
        check(size > 0) { "Server didn't return a valid Content-Length" }

        val pool = Executors.newFixedThreadPool(threads)
        try {
            FileChannel.open(Paths.get(outputPath), CREATE, WRITE, READ).use { channel ->
                channel.truncate(size)

                val jobs = mutableListOf<java.util.concurrent.Future<*>>()
                var pos = 0L
                while (pos < size) {
                    val start = pos
                    val end = minOf(pos + chunkSize - 1, size - 1)
                    jobs.add(pool.submit { fetchAndWrite(url, start, end, channel) })
                    pos = end + 1
                }

                jobs.forEach { it.get() }
            }
        } finally {
            pool.shutdown()
        }
    }

    private fun fetchContentLength(url: String): Long {
        val conn = URI(url).toURL().openConnection() as HttpURLConnection
        conn.requestMethod = "HEAD"
        conn.connect()
        return try { conn.contentLengthLong } finally { conn.disconnect() }
    }

    private fun fetchAndWrite(url: String, start: Long, end: Long, channel: FileChannel) {
        val conn = URI(url).toURL().openConnection() as HttpURLConnection
        conn.setRequestProperty("Range", "bytes=$start-$end")
        conn.connect()
        try {
            val data = conn.inputStream.readBytes()
            channel.write(ByteBuffer.wrap(data), start)
        } finally {
            conn.disconnect()
        }
    }
}

fun main(args: Array<String>) {
    if (args.size < 2) {
        println("Usage: downloader <url> <output-path>")
        return
    }
    println("Downloading ${args[0]} ...")
    Downloader().download(args[0], args[1])
    println("Saved to ${args[1]}")
}
