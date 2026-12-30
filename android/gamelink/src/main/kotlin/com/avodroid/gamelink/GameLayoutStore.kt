package com.avodroid.gamelink

import kotlinx.coroutines.flow.Flow

/** Where the host keeps the player's layouts ([LayoutJson]), which one each computer was last played with, and Game Link's one setting. */
interface GameLayoutStore {
    /** The player's own layouts, on every computer the same. */
    val own: Flow<List<GameLayout>>

    suspend fun update(change: (List<GameLayout>) -> List<GameLayout>)

    /** The layout last played on this computer: an own one's id or a template's. */
    val played: Flow<String?>

    suspend fun setPlayed(id: String)

    /** The phone vibrates as a control is tapped; on until the player turns it off. */
    val vibrates: Flow<Boolean>

    suspend fun setVibrates(on: Boolean)
}
