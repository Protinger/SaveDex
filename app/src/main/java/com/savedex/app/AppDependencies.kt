package com.savedex.app

import android.content.Context
import com.savedex.app.settings.SettingsStore
import com.savedex.app.sprites.SpriteRepository
import com.savedex.core.data.access.StorageAccessManager
import com.savedex.core.data.archive.LibraryFiles
import com.savedex.core.data.backup.BackupScheduler
import com.savedex.core.data.backup.CloudBackup
import com.savedex.app.launch.EmulatorLauncher
import com.savedex.app.launch.RomLocator
import com.savedex.core.data.preview.SlotPreviewStore
import com.savedex.core.data.scan.EmulatorSaveRepository
import com.savedex.core.data.scan.SaveScanner
import com.savedex.core.domain.BankRepository
import com.savedex.core.domain.RealSaveAccess
import com.savedex.core.domain.SaveRepository
import com.savedex.core.domain.SaveSummaryStore
import com.savedex.core.domain.usecase.ActivateSaveSlotUseCase
import com.savedex.core.domain.usecase.AutoBackupUseCase
import com.savedex.core.domain.usecase.BackupSaveUseCase
import com.savedex.core.domain.usecase.DeleteSaveSlotUseCase
import com.savedex.core.domain.usecase.CreateGameUseCase
import com.savedex.core.domain.usecase.CreateSaveSlotUseCase
import com.savedex.core.domain.usecase.DeleteGameUseCase
import com.savedex.core.domain.usecase.DepositPokemonUseCase
import com.savedex.core.domain.usecase.EditPokemonUseCase
import com.savedex.core.domain.usecase.EditSaveUseCase
import com.savedex.core.domain.usecase.InspectSaveUseCase
import com.savedex.core.domain.usecase.ListSaveVersionsUseCase
import com.savedex.core.domain.usecase.MergeDuplicateGamesUseCase
import com.savedex.core.domain.usecase.RenameSaveSlotUseCase
import com.savedex.core.domain.usecase.RestoreSaveVersionUseCase
import com.savedex.core.domain.usecase.TransferPokemonUseCase
import com.savedex.core.domain.usecase.WithdrawPokemonUseCase
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject

/** Everything [AppViewModel] and its layers need, gathered so the layers don't repeat the list. */
class AppDependencies @Inject constructor(
    @ApplicationContext val context: Context,
    val saveRepository: SaveRepository,
    val bankRepository: BankRepository,
    val summaryStore: SaveSummaryStore,
    val storageAccess: StorageAccessManager,
    val emulatorSaves: EmulatorSaveRepository,
    val scanner: SaveScanner,
    val backupScheduler: BackupScheduler,
    val createGame: CreateGameUseCase,
    val createSlot: CreateSaveSlotUseCase,
    val activateSlot: ActivateSaveSlotUseCase,
    val backupSave: BackupSaveUseCase,
    val restoreVersion: RestoreSaveVersionUseCase,
    val listVersions: ListSaveVersionsUseCase,
    val renameSlot: RenameSaveSlotUseCase,
    val deleteGame: DeleteGameUseCase,
    val inspectSave: InspectSaveUseCase,
    val editSave: EditSaveUseCase,
    val deposit: DepositPokemonUseCase,
    val withdraw: WithdrawPokemonUseCase,
    val transferPokemon: TransferPokemonUseCase,
    val editPokemon: EditPokemonUseCase,
    val realSaveAccess: RealSaveAccess,
    val settings: SettingsStore,
    val sprites: SpriteRepository,
    val deleteSlot: DeleteSaveSlotUseCase,
    val autoBackup: AutoBackupUseCase,
    val mergeDuplicates: MergeDuplicateGamesUseCase,
    val slotPreviews: SlotPreviewStore,
    val launcher: EmulatorLauncher,
    val roms: RomLocator,
    val libraryFiles: LibraryFiles,
    val cloud: CloudBackup,
)
