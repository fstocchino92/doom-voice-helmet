package com.latveria.doomcontrol

interface Platform {
    val name: String
}

expect fun getPlatform(): Platform
