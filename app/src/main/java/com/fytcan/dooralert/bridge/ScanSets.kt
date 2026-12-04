package com.fytcan.dooralert.bridge

import com.fytcan.core.CanKey

/** Bộ mã dùng khi Học nhanh / Wizard: đủ rộng để bắt mã cửa mà đăng ký chỉ mất vài giây. */
object ScanSets {
    val learn: List<CanKey> =
        (0..17).flatMap { m -> (0..255).map { CanKey(m, it) } } +
            (256..1199).map { CanKey(7, it) }
}
