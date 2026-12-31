package id.batsolution.droidscrcpy.adb

import android.content.Context
import android.os.Build
import android.sun.security.x509.AlgorithmId
import android.sun.security.x509.CertificateAlgorithmId
import android.sun.security.x509.CertificateExtensions
import android.sun.security.x509.CertificateIssuerName
import android.sun.security.x509.CertificateSerialNumber
import android.sun.security.x509.CertificateSubjectName
import android.sun.security.x509.CertificateValidity
import android.sun.security.x509.CertificateVersion
import android.sun.security.x509.CertificateX509Key
import android.sun.security.x509.KeyIdentifier
import android.sun.security.x509.PrivateKeyUsageExtension
import android.sun.security.x509.SubjectKeyIdentifierExtension
import android.sun.security.x509.X500Name
import android.sun.security.x509.X509CertImpl
import android.sun.security.x509.X509CertInfo
import io.github.muntashirakon.adb.AbsAdbConnectionManager
import io.github.muntashirakon.adb.AdbStream
import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.security.KeyFactory
import java.security.KeyPairGenerator
import java.security.PrivateKey
import java.security.SecureRandom
import java.security.cert.Certificate
import java.security.cert.CertificateFactory
import java.security.spec.PKCS8EncodedKeySpec
import java.util.Date
import java.util.concurrent.TimeUnit

class DroidAdbManager private constructor(context: Context) : AbsAdbConnectionManager() {

    private val privateKeyInternal: PrivateKey
    private val certificateInternal: Certificate

    init {
        setApi(Build.VERSION.SDK_INT)
        setTimeout(30, TimeUnit.SECONDS)

        val keyFile = File(context.filesDir, "adb_key.pk8")
        val certFile = File(context.filesDir, "adb_cert.der")

        val loaded = tryLoadIdentity(keyFile, certFile)
        if (loaded != null) {
            privateKeyInternal = loaded.first
            certificateInternal = loaded.second
        } else {
            val generated = generateAndSaveIdentity(keyFile, certFile)
            privateKeyInternal = generated.first
            certificateInternal = generated.second
        }
    }

    override fun getPrivateKey(): PrivateKey = privateKeyInternal

    override fun getCertificate(): Certificate = certificateInternal

    override fun getDeviceName(): String = "DroidScrcpy-${Build.MODEL.replace(" ", "_")}"

    @Synchronized
    fun connectFresh(host: String, port: Int): Boolean {
        try {
            disconnect()
        } catch (_: Exception) {
        }
        setHostAddress(host)
        return connect(host, port)
    }

    fun shellExec(command: String): String {
        val out = ByteArrayOutputStream()
        val stream = openStream("shell:$command")
        try {
            val input = stream.openInputStream()
            val buf = ByteArray(4096)
            while (true) {
                val n = try {
                    input.read(buf)
                } catch (e: IOException) {
                    // libadb-android 3.1.1 bug: AdbStream.read() throws IOException("Stream closed.")
                    // on the read right after draining the final chunk when adbd sent A_CLSE.
                    // Treat that specific message as normal EOF if the ADB connection itself is still alive.
                    if (e.message == "Stream closed." && isConnected) {
                        break
                    }
                    throw e
                }
                if (n <= 0) break
                out.write(buf, 0, n)
            }
        } finally {
            try {
                stream.close()
            } catch (_: Exception) {
            }
        }
        return out.toString(Charsets.UTF_8.name()).trim()
    }

    /**
     * Pushes a stream to [remotePath] using the ADB `sync:` protocol.
     * Uses <= 4080-byte DATA payloads so every AdbStream.write() stays under the
     * minimum legacy maxData (4096 bytes) and properly awaits A_OKAY acknowledgments.
     */
    fun pushStream(
        input: InputStream,
        remotePath: String,
        totalBytes: Long = 0L,
        modeOctal: Int = 0b100_000_110_100_100,
        onProgress: ((sent: Long, total: Long) -> Unit)? = null
    ) {
        // Default mode 0b100_000_110_100_100 == 0100644 (regular file, rw-r--r--)
        openStream("sync:").use { stream ->
            val out = stream.openOutputStream()
            val inp = DataInputStream(BufferedInputStream(stream.openInputStream()))

            // 1. SEND header
            val pathSpec = "$remotePath,$modeOctal".toByteArray(Charsets.UTF_8)
            val sendHeader = ByteBuffer.allocate(8 + pathSpec.size).order(ByteOrder.LITTLE_ENDIAN).apply {
                put("SEND".toByteArray(Charsets.US_ASCII))
                putInt(pathSpec.size)
                put(pathSpec)
            }.array()
            out.write(sendHeader)
            out.flush()

            // 2. DATA chunks: use up to 65520 bytes when peer maxData allows (12 chunks for 734 KB!),
            //    falling back to 4080 bytes for legacy adbd so every write awaits A_OKAY properly.
            val peerMaxData = try {
                adbConnection?.maxData ?: 4096
            } catch (_: Exception) {
                4096
            }
            val maxChunk = if (peerMaxData >= 65536) 65520 else 4080
            val chunkBuf = ByteArray(8 + maxChunk)
            chunkBuf[0] = 'D'.code.toByte()
            chunkBuf[1] = 'A'.code.toByte()
            chunkBuf[2] = 'T'.code.toByte()
            chunkBuf[3] = 'A'.code.toByte()

            var sent = 0L
            var lastReportedPct = -1
            while (true) {
                val read = input.read(chunkBuf, 8, maxChunk)
                if (read <= 0) break
                // Write 4-byte little-endian payload length directly into bytes 4..7
                // (never use ByteBuffer.wrap(arr, 4, 4).clear(), which resets position to 0!)
                chunkBuf[4] = (read and 0xFF).toByte()
                chunkBuf[5] = ((read ushr 8) and 0xFF).toByte()
                chunkBuf[6] = ((read ushr 16) and 0xFF).toByte()
                chunkBuf[7] = ((read ushr 24) and 0xFF).toByte()
                out.write(chunkBuf, 0, 8 + read)
                out.flush()
                sent += read
                if (totalBytes > 0 && onProgress != null) {
                    val pct = ((sent * 100L) / totalBytes).toInt().coerceIn(0, 100)
                    if (pct >= lastReportedPct + 10 || pct == 100) {
                        lastReportedPct = pct
                        onProgress(sent, totalBytes)
                    }
                }
            }

            // 3. DONE header (mtime in seconds)
            val mtimeSec = (System.currentTimeMillis() / 1000L).toInt()
            val doneHeader = ByteBuffer.allocate(8).order(ByteOrder.LITTLE_ENDIAN).apply {
                put("DONE".toByteArray(Charsets.US_ASCII))
                putInt(mtimeSec)
            }.array()
            out.write(doneHeader)
            out.flush()

            // 4. Read OKAY / FAIL response
            val resp = ByteArray(8)
            inp.readFully(resp)
            val id = String(resp, 0, 4, Charsets.US_ASCII)
            val respLen = ByteBuffer.wrap(resp, 4, 4).order(ByteOrder.LITTLE_ENDIAN).int
            if (id == "FAIL") {
                val errBytes = ByteArray(respLen.coerceIn(0, 4096))
                if (errBytes.isNotEmpty()) inp.readFully(errBytes)
                throw IOException("ADB push gagal: ${String(errBytes, Charsets.UTF_8)}")
            } else if (id != "OKAY") {
                throw IOException("Respons ADB sync tidak dikenal: $id")
            }

            // 5. QUIT cleanly
            val quitHeader = ByteBuffer.allocate(8).order(ByteOrder.LITTLE_ENDIAN).apply {
                put("QUIT".toByteArray(Charsets.US_ASCII))
                putInt(0)
            }.array()
            try {
                out.write(quitHeader)
                out.flush()
            } catch (_: Exception) {
            }
        }
    }

    fun openLocalAbstract(name: String): AdbStream = openStream("localabstract:$name")

    private fun tryLoadIdentity(keyFile: File, certFile: File): Pair<PrivateKey, Certificate>? {
        if (!keyFile.exists() || !certFile.exists()) return null
        return try {
            val keyBytes = keyFile.readBytes()
            val keyFactory = KeyFactory.getInstance("RSA")
            val privKey = keyFactory.generatePrivate(PKCS8EncodedKeySpec(keyBytes))
            val certFactory = CertificateFactory.getInstance("X.509")
            val cert = certFile.inputStream().use { certFactory.generateCertificate(it) }
            privKey to cert
        } catch (_: Exception) {
            null
        }
    }

    private fun generateAndSaveIdentity(keyFile: File, certFile: File): Pair<PrivateKey, Certificate> {
        val kpg = KeyPairGenerator.getInstance("RSA")
        kpg.initialize(2048, SecureRandom())
        val pair = kpg.generateKeyPair()

        val algName = "SHA256withRSA"
        val now = Date()
        val expiry = Date(now.time + 20L * 365L * 24L * 60L * 60L * 1000L)
        val subject = X500Name("CN=DroidScrcpy")
        val algId = AlgorithmId.get(algName)

        val extensions = CertificateExtensions().apply {
            set(
                "SubjectKeyIdentifier",
                SubjectKeyIdentifierExtension(KeyIdentifier(pair.public).identifier)
            )
            set(
                "PrivateKeyUsage",
                PrivateKeyUsageExtension(now, expiry)
            )
        }

        val info = X509CertInfo().apply {
            set(X509CertInfo.VERSION, CertificateVersion(CertificateVersion.V3))
            set(X509CertInfo.SERIAL_NUMBER, CertificateSerialNumber(SecureRandom().nextInt() and Int.MAX_VALUE))
            set(X509CertInfo.ALGORITHM_ID, CertificateAlgorithmId(algId))
            set(X509CertInfo.SUBJECT, CertificateSubjectName(subject))
            set(X509CertInfo.ISSUER, CertificateIssuerName(subject))
            set(X509CertInfo.KEY, CertificateX509Key(pair.public))
            set(X509CertInfo.VALIDITY, CertificateValidity(now, expiry))
            set(X509CertInfo.EXTENSIONS, extensions)
        }

        val cert = X509CertImpl(info)
        cert.sign(pair.private, algName)

        keyFile.writeBytes(pair.private.encoded)
        certFile.writeBytes(cert.encoded)
        return pair.private to cert
    }

    companion object {
        @Volatile
        private var instance: DroidAdbManager? = null

        fun getInstance(context: Context): DroidAdbManager {
            return instance ?: synchronized(this) {
                instance ?: DroidAdbManager(context.applicationContext).also { instance = it }
            }
        }
    }
}
