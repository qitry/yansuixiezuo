package com.yansui.writer

import rikka.shizuku.ShizukuProvider

/**
 * Shizuku's provider normally probes the Sui bridge in `onCreate`. That probe reaches hidden
 * system services and is unnecessary for plain Shizuku, so this subclass skips it. The provider
 * still receives the binder Shizuku sends through `call`; only the Sui auto-initialisation path
 * is dropped.
 */
class SafeShizukuProvider : ShizukuProvider() {
    override fun onCreate(): Boolean = true
}
