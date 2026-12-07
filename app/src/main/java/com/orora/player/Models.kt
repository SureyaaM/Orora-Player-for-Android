package com.orora.player

enum class RepeatMode {
    OFF,
    ALL,
    ONE;

    companion object {
        fun fromRaw(raw: Int) = entries.getOrElse(raw) { OFF }
    }
}