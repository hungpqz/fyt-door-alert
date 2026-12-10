package com.fytcan.dooralert.launcher

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import com.fytcan.core.Dock
import com.fytcan.core.assistant.SavedPlace
import com.fytcan.dooralert.assistant.AssistantPrefs
import com.fytcan.dooralert.ui.MainActivity

/** Dẫn đường và tìm nhạc: dùng chung cho màn chính, phím xe. */
object Nav {
    private fun start(ctx: Context, i: Intent): Boolean =
        runCatching { ctx.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.isSuccess

    /** Dẫn đường tới Nhà / Công ty đã lưu. Chưa lưu địa chỉ thì mở màn chính và hỏi địa chỉ. */
    fun toPlace(ctx: Context, p: SavedPlace) {
        val addr = AssistantPrefs.get(ctx).places.value[p].orEmpty().trim()
        if (addr.isEmpty()) {
            LauncherBus.askPlace.value = p.id
            showHome(ctx)
            return
        }
        to(ctx, addr)
    }

    fun to(ctx: Context, dest: String) {
        val nav = Intent(Intent.ACTION_VIEW, Uri.parse("google.navigation:q=" + Uri.encode(dest))).setPackage(Dock.MAPS)
        if (!start(ctx, nav) && !start(ctx, Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0?q=" + Uri.encode(dest))))) {
            Toast.makeText(ctx, "Không mở được Google Maps", Toast.LENGTH_SHORT).show()
        }
    }

    fun findGas(ctx: Context) {
        val i = Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0?q=" + Uri.encode("cây xăng"))).setPackage(Dock.MAPS)
        if (!start(ctx, i)) start(ctx, Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0?q=" + Uri.encode("cây xăng"))))
    }

    /** Mở trang kết quả tìm bài trong YouTube Music (app ngoài không đọc được danh sách bài của YT Music). */
    fun musicSearch(ctx: Context, q: String) {
        val url = "https://music.youtube.com/search?q=" + Uri.encode(q.trim())
        val i = Intent(Intent.ACTION_VIEW, Uri.parse(url)).setPackage(Dock.YT_MUSIC)
        if (start(ctx, i)) return
        // Không có app YT Music: thử phát theo tìm kiếm bằng app nhạc bất kỳ, rồi trình duyệt.
        val play = Intent(android.provider.MediaStore.INTENT_ACTION_MEDIA_PLAY_FROM_SEARCH)
            .putExtra(android.app.SearchManager.QUERY, q)
        if (!start(ctx, play)) start(ctx, Intent(Intent.ACTION_VIEW, Uri.parse(url)))
    }

    /** Đưa màn HOME (DoorAlert) lên trước. */
    fun showHome(ctx: Context) {
        start(ctx, Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_REORDER_TO_FRONT))
    }
}
