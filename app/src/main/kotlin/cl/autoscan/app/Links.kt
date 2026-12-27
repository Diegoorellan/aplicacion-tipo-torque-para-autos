package cl.autoscan.app

import android.annotation.SuppressLint
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothSocket
import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import cl.autoscan.core.ObdException
import cl.autoscan.core.ObdTransport
import cl.autoscan.core.SimulatedCar
import cl.autoscan.core.StreamTransport
import java.io.Closeable
import java.io.IOException
import java.net.InetSocketAddress
import java.net.Socket
import java.util.UUID

sealed interface Target {
    val label: String
    data object Demo : Target { override val label = "Modo demo" }
    data class Bt(val address: String, override val label: String) : Target
    data class Wifi(val host: String, val port: Int) : Target { override val label get() = "WiFi $host:$port" }

    fun save() = when (this) { Demo -> "demo"; is Bt -> "bt|$address|$label"; is Wifi -> "wifi|$host|$port" }
    companion object {
        fun load(s: String?): Target? = s?.split('|', limit = 3)?.let { when (it[0]) {
            "bt" -> Bt(it[1], it[2]); "wifi" -> Wifi(it[1], it[2].toIntOrNull() ?: 35000); "demo" -> Demo; else -> null } }
    }
}

object Links {
    private val SPP = UUID.fromString("00001101-0000-1000-8000-00805F9B34FB")

    /** [opening] recibe el socket antes de conectar, para poder cancelar una conexión que quedó esperando. */
    fun open(ctx: Context, t: Target, opening: (Closeable) -> Unit): ObdTransport = when (t) {
        Target.Demo -> SimulatedCar(latencyMs = 25)
        is Target.Bt -> bluetooth(ctx, t, opening)
        is Target.Wifi -> wifi(ctx, t, opening)
    }

    @SuppressLint("MissingPermission")
    fun paired(ctx: Context): List<Target.Bt> = ctx.getSystemService(BluetoothManager::class.java)?.adapter?.bondedDevices.orEmpty()
        .map { Target.Bt(it.address, (it.name ?: it.address).replace('|', ' ')) }.sortedByDescending { looksLikeObd(it.label) }
    fun looksLikeObd(n: String) = Regex("OBD|ELM|V-?LINK|VGATE|ICAR|SCAN|CAR", RegexOption.IGNORE_CASE).containsMatchIn(n)
    fun bluetoothOn(ctx: Context) = ctx.getSystemService(BluetoothManager::class.java)?.adapter?.isEnabled == true

    @SuppressLint("MissingPermission")
    private fun bluetooth(ctx: Context, t: Target.Bt, opening: (Closeable) -> Unit): ObdTransport {
        val ad = ctx.getSystemService(BluetoothManager::class.java)?.adapter ?: throw ObdException("Este teléfono no tiene Bluetooth.")
        if (!ad.isEnabled) throw ObdException("El Bluetooth está apagado. Enciéndelo e intenta otra vez.")
        val d: BluetoothDevice = ad.getRemoteDevice(t.address)
        // Los adaptadores baratos no siempre publican bien el servicio: se prueban las tres vías conocidas.
        val ways: List<() -> BluetoothSocket> = listOf(
            { d.createRfcommSocketToServiceRecord(SPP) }, { d.createInsecureRfcommSocketToServiceRecord(SPP) },
            { d.javaClass.getMethod("createRfcommSocket", Int::class.javaPrimitiveType).invoke(d, 1) as BluetoothSocket })
        for (w in ways) {
            val s = try { w() } catch (e: SecurityException) { throw e } catch (e: Exception) { continue }
            opening(s)
            try { s.connect(); return StreamTransport(s.inputStream, s.outputStream) { runCatching { s.close() } } }
            catch (e: IOException) { runCatching { s.close() } }
        }
        throw ObdException("No se pudo conectar con ${t.label}. Revisa que esté enchufado, que el auto tenga el contacto puesto y que otra app no lo esté usando.")
    }

    private fun wifi(ctx: Context, t: Target.Wifi, opening: (Closeable) -> Unit): ObdTransport {
        val cm = ctx.getSystemService(ConnectivityManager::class.java)
        // La red del adaptador no tiene internet y Android preferiría los datos móviles: hay que elegirla a mano.
        @Suppress("DEPRECATION") val net = cm.allNetworks.firstOrNull { cm.getNetworkCapabilities(it)?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true }
            ?: throw ObdException("Conéctate primero a la red WiFi del adaptador.")
        val s: Socket = net.socketFactory.createSocket()
        opening(s)
        try { s.connect(InetSocketAddress(t.host, t.port), 6000); s.tcpNoDelay = true }
        catch (e: IOException) { runCatching { s.close() }; throw ObdException("El adaptador WiFi no respondió en ${t.host}:${t.port}.") }
        return StreamTransport(s.getInputStream(), s.getOutputStream()) { runCatching { s.close() } }
    }
}
