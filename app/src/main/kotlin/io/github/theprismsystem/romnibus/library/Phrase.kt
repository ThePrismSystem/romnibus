package io.github.theprismsystem.romnibus.library

import androidx.annotation.StringRes

/** A string resource [id] and the value it's filled with, if it takes one. */
data class Phrase(
    @param:StringRes val id: Int,
    val arg: String? = null,
)
