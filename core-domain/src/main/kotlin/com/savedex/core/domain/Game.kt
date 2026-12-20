package com.savedex.core.domain

/**
 * Identity of a game a save belongs to. [id] is derived from the ROM/save
 * itself (e.g. a hash of the save's header) rather than assigned
 * sequentially, so the same game re-discovered on a later scan resolves to
 * the same [Game] row instead of creating a duplicate.
 *
 * [realPath] is the emulator's live save path for this game, as known at the
 * time the game was registered (see `CreateGameUseCase`) — the same value
 * every `SaveSlot` of this game reads/writes through when activated,
 * backed up, or restored. It can go stale the same way any [RealSaveAccess]
 * path can (a granted SAF tree changing, a reinstalled emulator); callers
 * that detect this should re-register it rather than mutate history.
 */
data class Game(
    val id: String,
    val title: String,
    val generation: Int,
    val sourceEmulator: Emulator,
    val realPath: String,
)
