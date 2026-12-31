package id.batsolution.droidscrcpy

import android.app.Application
import java.io.File
import java.io.PrintWriter
import java.io.StringWriter

class DroidScrcpyApp : Application() {
    override fun onCreate() {
        super.onCreate()
        val defaultHandler = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            try {
                val sw = StringWriter()
                throwable.printStackTrace(PrintWriter(sw))
                val file = File(filesDir, CRASH_LOG_FILE)
                file.writeText("Thread: ${thread.name}\n\n${sw.toString().take(4000)}")
            } catch (_: Exception) {
            }
            defaultHandler?.uncaughtException(thread, throwable)
        }
    }

    companion object {
        const val CRASH_LOG_FILE = "last_crash.txt"
    }
}
