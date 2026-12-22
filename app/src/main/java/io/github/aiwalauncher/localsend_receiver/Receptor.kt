package io.github.aiwalauncher.localsend_receiver

import android.content.Context
import android.net.wifi.WifiManager
import android.os.Build
import android.os.Environment
import androidx.compose.runtime.*
import org.json.JSONObject
import java.io.*
import java.net.*
import java.security.MessageDigest
import java.util.UUID
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

class Pedido(val ip: String, val alias: String, val cantidad: Int, val bytes: Long) {
    val espera = CountDownLatch(1)
    @Volatile var aceptado = false
    fun responder(si: Boolean) { aceptado = si; espera.countDown() }
}

private class Archivo(val nombre: String, val bytes: Long, val sha: String, val token: String)
private class Sesion(val id: String, val ip: String, val archivos: MutableMap<String, Archivo>) {
    @Volatile var actividad = System.currentTimeMillis()
}

private fun publica(tipo: String) = File(Environment.getExternalStoragePublicDirectory(tipo), "Forja Recibo")

/** Descargas/Forja Recibo (o Documentos). En Android 10 o anterior, la carpeta privada. */
fun carpeta(context: Context): File {
    val privada = context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS)!!
    if (Build.VERSION.SDK_INT < 30) return privada
    val tipo = context.getSharedPreferences("launcher", Context.MODE_PRIVATE)
        .getString("carpeta", null) ?: Environment.DIRECTORY_DOWNLOADS
    val elegida = publica(tipo)
    return if (elegida.isDirectory || elegida.mkdirs()) elegida else privada
}

/** Trae a la carpeta actual lo recibido antes en otras ubicaciones. */
private fun traer(context: Context) {
    val destino = carpeta(context)
    val origenes = listOf(context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS)!!,
        publica(Environment.DIRECTORY_DOWNLOADS), publica(Environment.DIRECTORY_DOCUMENTS))
    origenes.filter { it != destino }.forEach { origen ->
        origen.listFiles()?.filter { it.isFile && it.extension != "part" }?.forEach { f ->
            runCatching {
                val nuevo = File(destino, f.name)
                if (!nuevo.exists()) { f.copyTo(nuevo); f.delete() }
            }
        }
    }
}

/** Receptor LocalSend v2: descubrimiento por multicast y servidor HTTPS. */
class Receptor(private val context: Context) {
    var pedido by mutableStateOf<Pedido?>(null); private set
    var nombre by mutableStateOf(""); private set
    var error by mutableStateOf(false); private set
    var recibidos by mutableIntStateOf(0); private set

    private val hilos = Executors.newCachedThreadPool()
    private val cupo = java.util.concurrent.Semaphore(16)
    private var servidor: ServerSocket? = null
    private var udp: MulticastSocket? = null
    private var candado: WifiManager.MulticastLock? = null
    @Volatile private var activo = false
    @Volatile private var sesion: Sesion? = null

    fun iniciar() {
        activo = true
        hilos.execute {
            try {
                val yo = Identidad(context)
                nombre = yo.alias
                traer(context)
                recibidos++
                carpeta(context).listFiles()?.filter { it.extension == "part" }?.forEach { it.delete() }
                val s = yo.ssl.serverSocketFactory.createServerSocket(PUERTO)
                servidor = s
                if (!activo) { s.close(); return@execute }
                hilos.execute { descubrir(yo) }
                while (activo) {
                    val cliente = s.accept()
                    // Solo red local y como máximo 16 conexiones a la vez.
                    val origen = cliente.inetAddress
                    val local = origen.isSiteLocalAddress || origen.isLinkLocalAddress || origen.isLoopbackAddress
                    if (!local || !cupo.tryAcquire()) { cliente.close(); continue }
                    hilos.execute { try { atender(cliente, yo) } finally { cupo.release() } }
                }
            } catch (e: Exception) {
                if (activo) error = true
            }
        }
    }

    fun detener() {
        activo = false
        pedido?.responder(false)
        runCatching { servidor?.close() }
        runCatching { udp?.close() }
        runCatching { candado?.release() }
        hilos.shutdown()
    }

    private fun descubrir(yo: Identidad) = runCatching {
        candado = context.getSystemService(WifiManager::class.java)
            .createMulticastLock("forja").apply { acquire() }
        val grupo = InetAddress.getByName("224.0.0.167")
        val socket = MulticastSocket(PUERTO)
        udp = socket
        val redes = NetworkInterface.getNetworkInterfaces().toList().filter { r ->
            r.isUp && !r.isLoopback && r.supportsMulticast() && r.inetAddresses.toList().any { it is Inet4Address }
        }
        redes.forEach { runCatching { socket.joinGroup(InetSocketAddress(grupo, PUERTO), it) } }
        fun enviar(anuncio: Boolean) {
            val datos = yo.info().put("announce", anuncio).toString().toByteArray()
            redes.forEach {
                runCatching {
                    socket.networkInterface = it
                    socket.send(DatagramPacket(datos, datos.size, grupo, PUERTO))
                }
            }
        }
        socket.soTimeout = 1000
        var ultimo = 0L
        val buffer = ByteArray(8192)
        while (activo) {
            if (System.currentTimeMillis() - ultimo > 5000) { enviar(true); ultimo = System.currentTimeMillis() }
            try {
                val p = DatagramPacket(buffer, buffer.size)
                socket.receive(p)
                val j = JSONObject(String(p.data, 0, p.length))
                if (j.optString("fingerprint") != yo.huella && j.optBoolean("announce")) enviar(false)
            } catch (e: SocketTimeoutException) {
            } catch (e: org.json.JSONException) {
            }
        }
    }

    private fun linea(entrada: InputStream): String {
        val s = StringBuilder()
        while (true) {
            val c = entrada.read()
            if (c < 0 || c == 10) return s.toString().trimEnd()
            s.append(c.toChar())
            if (s.length > 8192) throw IOException("Cabecera demasiado larga")
        }
    }

    private fun copiar(entrada: InputStream, salida: OutputStream, total: Long) {
        val buffer = ByteArray(65536)
        var falta = total
        while (falta > 0) {
            val n = entrada.read(buffer, 0, minOf(falta, buffer.size.toLong()).toInt())
            if (n < 0) throw EOFException()
            salida.write(buffer, 0, n)
            falta -= n
            sesion?.actividad = System.currentTimeMillis()
        }
    }

    private fun cuerpo(entrada: InputStream, cabeceras: Map<String, String>, salida: OutputStream, limite: Long) {
        if (cabeceras["transfer-encoding"]?.contains("chunked") == true) {
            var total = 0L
            while (true) {
                val n = linea(entrada).substringBefore(';').trim().toLong(16)
                if (n == 0L) break
                total += n
                if (n < 0 || total > limite) throw IOException("Demasiado grande")
                copiar(entrada, salida, n)
                linea(entrada)
            }
        } else {
            val n = cabeceras["content-length"]?.toLong() ?: 0L
            if (n > limite) throw IOException("Demasiado grande")
            copiar(entrada, salida, n)
        }
    }

    private fun atender(cliente: Socket, yo: Identidad) {
        runCatching {
            cliente.use { c ->
                c.soTimeout = 30_000
                val entrada = BufferedInputStream(c.getInputStream())
                val partes = linea(entrada).split(" ")
                val ruta = partes[1].substringBefore('?')
                val query = partes[1].substringAfter('?', "").split("&")
                    .associate { it.substringBefore('=') to URLDecoder.decode(it.substringAfter('='), "UTF-8") }
                val cabeceras = generateSequence { linea(entrada).ifEmpty { null } }.take(60)
                    .associate { it.substringBefore(':').lowercase() to it.substringAfter(':').trim() }
                if (cabeceras["expect"] != null) c.getOutputStream().write("HTTP/1.1 100 Continue\r\n\r\n".toByteArray())
                val ip = c.inetAddress.hostAddress.orEmpty()
                fun json() = ByteArrayOutputStream().also { cuerpo(entrada, cabeceras, it, 4_000_000) }.toString("UTF-8")
                val (codigo, respuesta) = when (ruta.substringAfterLast('/')) {
                    "info" -> 200 to yo.info().toString()
                    "register" -> { json(); 200 to yo.info().toString() }
                    "prepare-upload" -> preparar(JSONObject(json()), ip)
                    "upload" -> subir(entrada, cabeceras, query, ip)
                    "cancel" -> {
                        if (sesion?.ip == ip) sesion = null
                        pedido?.takeIf { it.ip == ip }?.responder(false)
                        200 to ""
                    }
                    else -> 404 to ""
                }
                val datos = respuesta.toByteArray()
                c.getOutputStream().apply {
                    write("HTTP/1.1 $codigo OK\r\nContent-Type: application/json\r\nContent-Length: ${datos.size}\r\nConnection: close\r\n\r\n".toByteArray())
                    write(datos)
                    flush()
                }
            }
        }
    }

    private fun preparar(j: JSONObject, ip: String): Pair<Int, String> {
        val files = j.getJSONObject("files")
        if (files.length() !in 1..500) return 400 to ""
        val archivos = HashMap<String, Archivo>()
        files.keys().forEach { id ->
            val f = files.getJSONObject(id)
            archivos[id] = Archivo(f.getString("fileName"), f.getLong("size"),
                if (f.isNull("sha256")) "" else f.optString("sha256"), UUID.randomUUID().toString())
        }
        if (archivos.values.any { it.bytes !in 0..(1L shl 40) }) return 400 to ""
        val total = archivos.values.sumOf { it.bytes }
        val nuevo = Pedido(ip, j.getJSONObject("info").optString("alias").take(40), archivos.size, total)
        synchronized(this) {
            val s = sesion
            if (pedido != null || (s != null && System.currentTimeMillis() - s.actividad < 60_000)) return 409 to ""
            if (total > carpeta(context).usableSpace) return 500 to ""
            pedido = nuevo
        }
        nuevo.espera.await(60, TimeUnit.SECONDS)
        pedido = null
        if (!nuevo.aceptado) return 403 to ""
        val s = Sesion(UUID.randomUUID().toString(), ip, archivos)
        sesion = s
        val tokens = JSONObject()
        archivos.forEach { (id, a) -> tokens.put(id, a.token) }
        return 200 to JSONObject().put("sessionId", s.id).put("files", tokens).toString()
    }

    private fun subir(entrada: InputStream, cabeceras: Map<String, String>,
                      q: Map<String, String>, ip: String): Pair<Int, String> {
        val s = sesion
        val id = q["fileId"].orEmpty()
        val a = s?.let { synchronized(it) { it.archivos[id] } }
        if (s == null || a == null || s.id != q["sessionId"] || a.token != q["token"] || s.ip != ip) return 403 to ""
        val temporal = File(carpeta(context), UUID.randomUUID().toString() + ".part")
        try {
            temporal.outputStream().use { cuerpo(entrada, cabeceras, it, a.bytes) }
            if (temporal.length() != a.bytes) return 500 to ""
            if (a.sha.isNotEmpty()) {
                val hash = MessageDigest.getInstance("SHA-256")
                temporal.inputStream().use { e ->
                    val b = ByteArray(65536)
                    while (true) { val n = e.read(b); if (n < 0) break; hash.update(b, 0, n) }
                }
                if (!hash.digest().hex().equals(a.sha, true)) return 422 to ""
            }
            val limpio = a.nombre.substringAfterLast('/').substringAfterLast('\\')
                .replace(Regex("[^\\p{L}\\p{N}._ ()-]"), "_").trimStart('.').takeLast(100).ifEmpty { "archivo" }
            synchronized(this) {
                var destino = File(carpeta(context), limpio)
                var n = 1
                while (destino.exists()) destino = File(carpeta(context), "${n++}_$limpio")
                if (!temporal.renameTo(destino)) return 500 to ""
            }
            synchronized(s) { s.archivos.remove(id); if (s.archivos.isEmpty()) sesion = null }
            recibidos++
            return 200 to ""
        } finally {
            temporal.delete()
        }
    }
}
