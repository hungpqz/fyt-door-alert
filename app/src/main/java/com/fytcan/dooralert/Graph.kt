package com.fytcan.dooralert

import android.content.Context
import com.fytcan.core.CanSource
import com.fytcan.dooralert.bridge.FakeSyuSource
import com.fytcan.dooralert.bridge.SyuBridge
import com.fytcan.dooralert.debug.Labels
import com.fytcan.dooralert.debug.LiveBoard
import com.fytcan.dooralert.debug.LiveValues
import com.fytcan.dooralert.profile.ProfileRepository
import java.io.File

/**
 * Nơi giữ các đối tượng dùng chung (DI thủ công, đủ cho app nhỏ).
 * Một CanSource duy nhất cho cả service và các màn hình.
 */
object Graph {
    @Volatile private var src: CanSource? = null
    @Volatile private var settingsInst: Settings? = null
    @Volatile private var profileInst: ProfileRepository? = null
    @Volatile private var labelsInst: Labels? = null
    @Volatile private var liveInst: LiveValues? = null
    @Volatile private var boardInst: LiveBoard? = null
    @Volatile private var keysInst: com.fytcan.dooralert.keys.KeyMapRepository? = null

    fun settings(ctx: Context): Settings = settingsInst ?: synchronized(this) {
        settingsInst ?: Settings(ctx.applicationContext).also { settingsInst = it }
    }

    fun profiles(ctx: Context): ProfileRepository = profileInst ?: synchronized(this) {
        profileInst ?: ProfileRepository(ctx.applicationContext).also { profileInst = it }
    }

    fun labels(ctx: Context): Labels = labelsInst ?: synchronized(this) {
        labelsInst ?: Labels(ctx.applicationContext).also { labelsInst = it }
    }

    fun source(ctx: Context): CanSource = src ?: synchronized(this) {
        src ?: run {
            val app = ctx.applicationContext
            if (settings(app).useFake) FakeSyuSource(replayFile(app)) else SyuBridge(app)
        }.also { src = it }
    }

    /** Giá trị mới nhất của mọi mã đang nghe (dùng cho màn Cửa, Wizard, Debug). */
    fun live(ctx: Context): LiveValues = liveInst ?: synchronized(this) {
        liveInst ?: LiveValues(source(ctx)).also { liveInst = it }
    }

    /** Bảng tín hiệu (điện áp, số lùi, phím…) cho overlay và màn Ghi log. */
    fun board(ctx: Context): LiveBoard = boardInst ?: synchronized(this) {
        boardInst ?: LiveBoard(source(ctx), profiles(ctx).profile, labels(ctx)).also { boardInst = it }
    }

    /** Phím xe đã gán chức năng (keymap.json). */
    fun keys(ctx: Context): com.fytcan.dooralert.keys.KeyMapRepository = keysInst ?: synchronized(this) {
        keysInst ?: com.fytcan.dooralert.keys.KeyMapRepository(ctx.applicationContext).also { keysInst = it }
    }

    /** Đổi nguồn dữ liệu (thật/giả). Service tự khởi động lại để dùng nguồn mới. */
    fun switchSource(ctx: Context, fake: Boolean) = synchronized(this) {
        settings(ctx).useFake = fake
        src?.stop()
        liveInst?.close()
        boardInst?.close()
        src = null
        liveInst = null
        boardInst = null
    }

    fun replayFile(ctx: Context) = File(com.fytcan.dooralert.AppDirs.data(ctx), "replay.csv")
}
