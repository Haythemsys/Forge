package com.motionforge.infrastructure.logging

import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import timber.log.Timber
import java.io.File
import java.io.FileWriter
import java.io.PrintWriter
import java.text.SimpleDateFormat
import java.util.*
import java.util.concurrent.ConcurrentLinkedQueue
import kotlin.concurrent.thread

/**
 * Async file logger that writes to disk without blocking the calling thread.
 * Uses a background thread with a bounded blocking queue.
 * Max log file size: 5MB, with rotation.
 */
class FileLogger private constructor(
    private val logDir: File,
    private val maxFileSizeBytes: Long = 5L * 1024 * 1024,
    private val dateFormat: SimpleDateFormat = SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS", Locale.US)
) {
    companion object {
        private const val LOG_TAG = "MotionForge"
        private const val MAX_QUEUED_LOGS = 500

        @Volatile
        private var instance: FileLogger? = null

        fun init(logDir: File): FileLogger {
            return instance ?: synchronized(this) {
                instance ?: FileLogger(logDir).also { instance = it }
            }
        }

        fun getInstance(): FileLogger? = instance
    }

    private val logQueue = ConcurrentLinkedQueue<LogEntry>()
    private var writerThread: Thread? = null
    private var currentLogFile: File? = null
    private var currentFileSize = 0L
    private val dateFormatter = ThreadLocal.withInitial { dateFormat }
    private var isRunning = false

    private data class LogEntry(
        val timestamp: String,
        val level: Int,
        val tag: String,
        val message: String,
        val throwable: Throwable? = null
    )

    /**
     * Start the async writer thread.
     */
    fun start() {
        if (isRunning) return
        isRunning = true
        ensureLogFile()

        writerThread = thread(name = "MotionForge-FileLogger", priority = Thread.MIN_PRIORITY) {
            while (isRunning || logQueue.isNotEmpty()) {
                drainQueue()
                Thread.sleep(100) // Yield to avoid busy-waiting
            }
        }
        Timber.d("FileLogger started — logDir=${logDir.absolutePath}")
    }

    /**
     * Stop the logger and flush pending entries.
     */
    fun stop() {
        isRunning = false
        writerThread?.interrupt()
        writerThread = null
        drainQueue() // Final drain
        Timber.d("FileLogger stopped")
    }

    /**
     * Log an entry asynchronously.
     */
    fun log(level: Int, tag: String, message: String, throwable: Throwable? = null) {
        if (!isRunning) return
        val entry = LogEntry(
            timestamp = dateFormatter.get()!!.format(Date()),
            level = level,
            tag = tag,
            message = message,
            throwable = throwable
        )
        if (logQueue.size >= MAX_QUEUED_LOGS) {
            logQueue.poll() // Drop oldest if full
        }
        logQueue.offer(entry)
    }

    private fun drainQueue() {
        val entries = mutableListOf<LogEntry>()
        while (true) {
            val entry = logQueue.poll() ?: break
            entries.add(entry)
        }

        if (entries.isEmpty()) return

        val file = ensureLogFile() ?: return
        try {
            PrintWriter(FileWriter(file, true)).use { pw ->
                for (entry in entries) {
                    val levelStr = when (entry.level) {
                        Log.DEBUG -> "D"
                        Log.INFO -> "I"
                        Log.WARN -> "W"
                        Log.ERROR -> "E"
                        else -> "V"
                    }
                    val line = buildString {
                        append(entry.timestamp)
                        append(" ")
                        append(levelStr)
                        append("/")
                        append(entry.tag)
                        append(": ")
                        append(entry.message)
                        if (entry.throwable != null) {
                            append("\n")
                            append(entry.throwable.stackTraceToString())
                        }
                    }
                    pw.println(line)
                    currentFileSize += line.length.toLong()
                }
            }
            // Check rotation
            if (currentFileSize >= maxFileSizeBytes) {
                rotateLog()
            }
        } catch (e: Exception) {
            // Silently ignore file I/O errors in logger
        }
    }

    private fun ensureLogFile(): File? {
        if (currentLogFile == null || !currentLogFile!!.exists()) {
            logDir.mkdirs()
            val timestamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
            currentLogFile = File(logDir, "motionforge_$timestamp.log")
            currentFileSize = 0L
        }
        return currentLogFile
    }

    private fun rotateLog() {
        val old = currentLogFile ?: return
        try {
            val archiveDir = File(logDir, "archive")
            archiveDir.mkdirs()
            val timestamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
            old.renameTo(File(archiveDir, "motionforge_$timestamp.log"))

            // Prune old archives — keep last 5
            val archives = archiveDir.listFiles { f -> f.name.startsWith("motionforge_") }
                ?.sortedByDescending { it.lastModified() }
                ?: emptyList()
            archives.drop(5).forEach { it.delete() }
        } catch (e: Exception) {
            // Ignore rotation errors
        }
        currentLogFile = null
        ensureLogFile()
    }

    fun getCurrentLogFile(): File? = currentLogFile
}

/**
 * Timber tree that forwards to FileLogger.
 */
class FileLoggingTree(private val fileLogger: FileLogger) : Timber.DebugTree() {
    override fun log(level: Int, tag: String?, message: String, t: Throwable?) {
        super.log(level, tag, message, t)
        fileLogger.log(level, tag ?: "", message, t)
    }
}
