package org.sonorahq.sonora.model

import android.content.Context

/**
 * Hands the core the app's context and folders. The core exports this function under exactly this
 * package and class (`crates/mobile/src/android.rs`), so neither can be renamed on its own.
 */
object NativeHost {
    init {
        System.loadLibrary("sonora_core")
    }

    @JvmStatic
    external fun attach(context: Context, files: String, caches: String)
}
