package com.alideniz.adtmusic.platform

import com.sun.jna.Library
import com.sun.jna.NativeLibrary

private const val RTLD_LAZY = 0x001
private const val RTLD_GLOBAL = 0x100

/**
 * Linux: sistemin C++ kitaplığını çizim kitaplığından (skiko) önce yükler. main'in ilk işi olmalı.
 *
 * skiko kendi içinde ayrı bir libstdc++ kopyası taşır. Ekran kartı sürücüsü ya da VLC sistemdekini sonradan
 * yükleyince iki kopya birbirine karışıyor ve uygulama açılırken, bazen şarkı yüklenirken çöküyordu (Ubuntu
 * 22.04 ve 24.04'te neredeyse her açılışta). Sistemdeki önce ve herkese açık yüklenince skiko da onu kullanır.
 */
fun loadSystemCppFirst() {
    if (!System.getProperty("os.name").orEmpty().startsWith("Linux")) return
    try {
        NativeLibrary.getInstance("libstdc++.so.6", mapOf(Library.OPTION_OPEN_FLAGS to (RTLD_LAZY or RTLD_GLOBAL)))
    } catch (_: Throwable) {
        // Bulunamazsa eskisi gibi açılır
    }
}

/**
 * Linux'ta pencerenin sistemdeki adı (WM_CLASS). Java bunu kendisi seçer ve ısınma iş parçacığı yüzünden
 * "java-lang-Thread" oluyordu; menü girişinin adıyla aynı olunca görev çubuğu doğru adı ve simgeyi gösterir.
 * Java bunun için bir ayar sunmadığından alan doğrudan yazılır; olmazsa yalnız görev çubuğundaki ad farklı kalır.
 */
fun setLinuxWindowClass(name: String) {
    if (!System.getProperty("os.name").orEmpty().startsWith("Linux")) return
    runCatching {
        val toolkit = java.awt.Toolkit.getDefaultToolkit().javaClass
        val field = toolkit.getDeclaredField("awtAppClassName")
        val unsafe = sun.misc.Unsafe::class.java.getDeclaredField("theUnsafe").apply { isAccessible = true }.get(null) as sun.misc.Unsafe
        @Suppress("DEPRECATION")
        unsafe.putObject(unsafe.staticFieldBase(field), unsafe.staticFieldOffset(field), name)
    }
}

/**
 * Süreci bitirir; kaydedilecek her şey yazıldıktan sonra çağrılır.
 *
 * Linux'ta olağan çıkış (halt dahil) C kitaplıklarının kapanış işlerini de çalıştırır. libGLX orada X11 kilidini
 * bekler; Java o anda kilidi tutan iş parçacığını dondurmuşsa ikisi birbirini sonsuza dek bekler ve uygulama
 * pencere kapandığı hâlde arkada açık kalır (yaklaşık 12 kapanışta 1). _exit bu işleri atlar.
 */
fun exitNow() {
    if (System.getProperty("os.name").orEmpty().startsWith("Linux")) runCatching {
        NativeLibrary.getInstance("c").getFunction("_exit").invoke(arrayOf<Any>(0))
    }
    Runtime.getRuntime().halt(0)
}
