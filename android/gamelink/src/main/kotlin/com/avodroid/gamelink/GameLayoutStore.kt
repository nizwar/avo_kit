package com.avodroid.gamelink

import kotlinx.coroutines.flow.Flow

/** Where the host keeps the player's layouts ([LayoutJson]) and which one each computer was last played with. */
interface GameLayoutStore {
    /** The player's own layouts, on every computer the same. */
    val own: Flow<List<GameLayout>>

    suspend fun update(change: (List<GameLayout>) -> List<GameLayout>)

    /** The layout last played on this computer: an own one's id or a template's. */
    val played: Flow<String?>

    suspend fun setPlayed(id: String)
}
