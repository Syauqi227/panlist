package com.metrolist.desktop.memory

import coil3.PlatformContext
import coil3.SingletonImageLoader
import com.sun.jna.Native
import com.sun.jna.Pointer
import com.sun.jna.win32.StdCallLibrary
import com.sun.jna.win32.W32APIOptions
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

object DesktopMemoryManager {
    private val scope = CoroutineScope(Dispatchers.Default)
    private var idleTrimJob: Job? = null

    @Volatile
    private var currentlyMinimized: Boolean = false

    private interface Kernel32Api : StdCallLibrary {
        fun GetCurrentProcess(): Pointer
        fun SetProcessWorkingSetSize(
            hProcess: Pointer,
            dwMinimumWorkingSetSize: Long,
            dwMaximumWorkingSetSize: Long
        ): Boolean

        companion object {
            val INSTANCE: Kernel32Api? = try {
                Native.load("kernel32", Kernel32Api::class.java, W32APIOptions.DEFAULT_OPTIONS)
            } catch (_: Throwable) {
                null
            }
        }
    }

    private interface PsapiApi : StdCallLibrary {
        fun EmptyWorkingSet(hProcess: Pointer): Boolean

        companion object {
            val INSTANCE: PsapiApi? = try {
                Native.load("psapi", PsapiApi::class.java, W32APIOptions.DEFAULT_OPTIONS)
            } catch (_: Throwable) {
                null
            }
        }
    }

    fun onWindowStateChanged(isMinimized: Boolean) {
        onIdleStateChanged(isMinimized = isMinimized, isPlaying = false)
    }

    fun onIdleStateChanged(isMinimized: Boolean, isPlaying: Boolean) {
        currentlyMinimized = isMinimized
        idleTrimJob?.cancel()
        if (isMinimized) {
            idleTrimJob = scope.launch {
                // Tahap 1: Tunggu transisi AWT/Skia selesai minimize sebelum memangkas RAM
                delay(1_500L)
                performMemoryTrim(isDeep = true)

                // Tahap 2: Jika tidak sedang memutar audio, pangkas sekali lagi setelah
                // seluruh aktivitas background (seperti jeda 15 detik Discord RPC) tuntas, lalu diam penuh.
                if (!isPlaying) {
                    delay(18_500L)
                    if (currentlyMinimized) {
                        performMemoryTrim(isDeep = true)
                    }
                }
            }
        }
    }

    fun onWindowFocusChanged(isFocused: Boolean) {
        if (currentlyMinimized) return
        if (!isFocused) {
            idleTrimJob?.cancel()
            idleTrimJob = scope.launch {
                // Jeda 30 detik saat jendela tidak fokus di background (misal sedang bermain game)
                delay(30_000L)
                if (!currentlyMinimized) {
                    performMemoryTrim(isDeep = false)
                }
            }
        } else {
            idleTrimJob?.cancel()
        }
    }

    fun performMemoryTrim(isDeep: Boolean = false) {
        try {
            // 1. Bersihkan memory cache Coil saat deep trim / minimize (Disk Cache lokal tetap utuh)
            if (isDeep) {
                try {
                    SingletonImageLoader.get(PlatformContext.INSTANCE).memoryCache?.clear()
                } catch (_: Throwable) {
                }
            }

            // 2. Beri sinyal GC untuk mengembalikan heap kosong ke OS (-XX:-ShrinkHeapInSteps)
            System.gc()

            // 3. Perintahkan Windows Kernel untuk memangkas Working Set (melepas halaman RAM fisik pasif)
            if (System.getProperty("os.name")?.contains("Windows", ignoreCase = true) == true) {
                val kernel = Kernel32Api.INSTANCE
                if (kernel != null) {
                    val process = kernel.GetCurrentProcess()
                    kernel.SetProcessWorkingSetSize(process, -1L, -1L)
                }
                val psapi = PsapiApi.INSTANCE
                if (psapi != null) {
                    val kernelInstance = Kernel32Api.INSTANCE
                    val process = kernelInstance?.GetCurrentProcess()
                    if (process != null) {
                        psapi.EmptyWorkingSet(process)
                    }
                }
            }
        } catch (_: Throwable) {
            // Graceful fallback
        }
    }
}
