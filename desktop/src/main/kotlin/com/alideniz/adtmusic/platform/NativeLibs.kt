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
