package com.sebxcode.vibely.server.utils
/** Same policy for profile JSON and stored photo bytes. */
fun canViewProfile(caller: String, owner: String, active: Boolean, blocked: Boolean): Boolean =
    caller==owner || (active && !blocked)
