import com.sun.net.httpserver.HttpServer
import org.junit.jupiter.api.Assertions.assertArrayEquals
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import java.io.File
import java.net.InetSocketAddress

class DownloaderTest {

    private val content = ByteArray(10_000) { (it % 256).toByte() }

    @Test
    fun `assembles chunks into correct file`() = withServer { port ->
        val out = tmpFile()
        Downloader(chunkSize = 1000, threads = 4).download("http://localhost:$port/file", out)
        assertArrayEquals(content, File(out).readBytes())
    }

    @Test
    fun `works when file fits in a single chunk`() = withServer { port ->
        val out = tmpFile()
        Downloader(chunkSize = 100_000L).download("http://localhost:$port/file", out)
        assertArrayEquals(content, File(out).readBytes())
    }

    @Test
    fun `throws when server returns no Content-Length`() {
        val server = HttpServer.create(InetSocketAddress(0), 0)
        server.createContext("/bad") { ex ->
            ex.sendResponseHeaders(200, -1)
            ex.close()
        }
        server.start()
        val port = server.address.port
        try {
            assertThrows<IllegalStateException> {
                Downloader().download("http://localhost:$port/bad", tmpFile())
            }
        } finally {
            server.stop(0)
        }
    }

    private fun withServer(block: (port: Int) -> Unit) {
        val server = HttpServer.create(InetSocketAddress(0), 0)
        server.createContext("/file") { exchange ->
            when (exchange.requestMethod) {
                "HEAD" -> {
                    exchange.responseHeaders["Accept-Ranges"] = listOf("bytes")
                    exchange.responseHeaders["Content-Length"] = listOf(content.size.toString())
                    exchange.sendResponseHeaders(200, -1)
                    exchange.close()
                }
                "GET" -> {
                    val (start, end) = parseRange(
                        exchange.requestHeaders.getFirst("Range") ?: "",
                        content.size
                    )
                    val chunk = content.copyOfRange(start, end + 1)
                    exchange.responseHeaders["Content-Range"] =
                        listOf("bytes $start-$end/${content.size}")
                    exchange.sendResponseHeaders(206, chunk.size.toLong())
                    exchange.responseBody.use { it.write(chunk) }
                    exchange.close()
                }
            }
        }
        server.start()
        try {
            block(server.address.port)
        } finally {
            server.stop(0)
        }
    }

    private fun parseRange(header: String, size: Int): Pair<Int, Int> {
        val m = Regex("""bytes=(\d+)-(\d+)""").find(header)
            ?: return 0 to size - 1
        return m.groupValues[1].toInt() to m.groupValues[2].toInt()
    }

    private fun tmpFile(): String =
        File.createTempFile("dl_test_", ".bin").also { it.deleteOnExit() }.absolutePath
}
