package pos

import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket

/** Keeps one copy of the app. A second launch asks the first to come to the front, then exits. */
object SingleInstance {
    private const val PORT = 47653
    private var server: ServerSocket? = null

    /** true = we are the first copy and may continue; false = another copy was woken, exit. */
    fun acquire(onWake: () -> Unit): Boolean {
        val lo = InetAddress.getByName("127.0.0.1")
        try {
            server = ServerSocket(PORT, 5, lo)
        } catch (e: Exception) {
            return try {
                Socket(lo, PORT).use { it.getOutputStream().apply { write("show\n".toByteArray()); flush() } }
                false
            } catch (e2: Exception) { true } // port taken by something else: just run
        }
        Thread {
            while (true) {
                try { server!!.accept().use { onWake() } } catch (e: Exception) { return@Thread }
            }
        }.apply { isDaemon = true }.start()
        return true
    }
}
