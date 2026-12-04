package com.fytcan.core

/** Gộp các sự kiện CAN thành trạng thái từng cửa theo hồ sơ. */
class DoorStateTracker(private val profile: DoorProfile) {
    private val state = mutableMapOf<Door, Boolean>()

    /** Trả về true nếu trạng thái có thay đổi. */
    fun onEvent(ev: CanEvent): Boolean {
        var changed = false
        for ((door, sig) in profile.doors) {
            val open = sig?.isOpen(ev) ?: continue
            if (state[door] != open) {
                state[door] = open
                changed = true
            }
        }
        return changed
    }

    val openDoors: Set<Door> get() = state.filterValues { it }.keys
}
