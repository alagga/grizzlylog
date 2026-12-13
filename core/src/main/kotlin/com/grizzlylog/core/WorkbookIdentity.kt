package com.grizzlylog.core

import java.security.MessageDigest

object WorkbookIdentity {
    fun sha256(bytes:ByteArray):String=MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it.toInt() and 255) }
    fun same(a:ByteArray,b:ByteArray):Boolean=a.contentEquals(b)
}
