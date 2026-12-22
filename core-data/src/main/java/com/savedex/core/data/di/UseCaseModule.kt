package com.savedex.core.data.di

import com.savedex.core.domain.AdvancedTools
import com.savedex.core.domain.BankRepository
import com.savedex.core.domain.RealSaveAccess
import com.savedex.core.domain.SaveBackupStore
import com.savedex.core.domain.SaveEditor
import com.savedex.core.domain.SaveRepository
import com.savedex.core.domain.SaveSummaryStore
import com.savedex.core.domain.usecase.ActivateSaveSlotUseCase
import com.savedex.core.domain.usecase.AutoBackupUseCase
import com.savedex.core.domain.usecase.BackupSaveUseCase
import com.savedex.core.domain.usecase.CreateGameUseCase
import com.savedex.core.domain.usecase.CreateSaveSlotUseCase
import com.savedex.core.domain.usecase.DeleteGameUseCase
import com.savedex.core.domain.usecase.DeleteSaveSlotUseCase
import com.savedex.core.domain.usecase.DepositPokemonUseCase
import com.savedex.core.domain.usecase.EditPokemonUseCase
import com.savedex.core.domain.usecase.EditSaveUseCase
import com.savedex.core.domain.usecase.ImportLibraryUseCase
import com.savedex.core.domain.usecase.InspectSaveUseCase
import com.savedex.core.domain.usecase.ListSaveVersionsUseCase
import com.savedex.core.domain.usecase.MergeDuplicateGamesUseCase
import com.savedex.core.domain.usecase.RenameSaveSlotUseCase
import com.savedex.core.domain.usecase.RestoreSaveVersionUseCase
import com.savedex.core.domain.usecase.SnapshotLibraryUseCase
import com.savedex.core.domain.usecase.TransferPokemonUseCase
import com.savedex.core.domain.usecase.WithdrawPokemonUseCase
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

/**
 * `:core-domain` stays free of DI annotations (see its module docs), so its
 * plain-constructor use cases are wired up here instead. All of them share
 * the default [com.savedex.core.domain.usecase.SaveWriteLock].
 */
@Module
@InstallIn(SingletonComponent::class)
object UseCaseModule {

    @Provides
    fun provideSnapshotLibraryUseCase(
        repository: SaveRepository,
        bankRepository: BankRepository,
    ): SnapshotLibraryUseCase = SnapshotLibraryUseCase(repository, bankRepository)

    @Provides
    fun provideImportLibraryUseCase(
        repository: SaveRepository,
        backupStore: SaveBackupStore,
        bankRepository: BankRepository,
    ): ImportLibraryUseCase = ImportLibraryUseCase(repository, backupStore, bankRepository)

    @Provides
    fun provideMergeDuplicateGamesUseCase(
        repository: SaveRepository,
        realSaveAccess: RealSaveAccess,
    ): MergeDuplicateGamesUseCase = MergeDuplicateGamesUseCase(repository, realSaveAccess)

    @Provides
    fun provideCreateGameUseCase(
        repository: SaveRepository,
        realSaveAccess: RealSaveAccess,
        backupStore: SaveBackupStore,
        summaries: SaveSummaryStore,
    ): CreateGameUseCase = CreateGameUseCase(repository, realSaveAccess, backupStore, summaries = summaries)

    @Provides
    fun provideCreateSaveSlotUseCase(
        repository: SaveRepository,
        realSaveAccess: RealSaveAccess,
        backupStore: SaveBackupStore,
    ): CreateSaveSlotUseCase = CreateSaveSlotUseCase(repository, realSaveAccess, backupStore)

    @Provides
    fun provideActivateSaveSlotUseCase(
        repository: SaveRepository,
        realSaveAccess: RealSaveAccess,
        backupStore: SaveBackupStore,
    ): ActivateSaveSlotUseCase = ActivateSaveSlotUseCase(repository, realSaveAccess, backupStore)

    @Provides
    fun provideBackupSaveUseCase(
        repository: SaveRepository,
        realSaveAccess: RealSaveAccess,
        backupStore: SaveBackupStore,
    ): BackupSaveUseCase = BackupSaveUseCase(repository, realSaveAccess, backupStore)

    @Provides
    fun provideAutoBackupUseCase(
        repository: SaveRepository,
        realSaveAccess: RealSaveAccess,
        backupStore: SaveBackupStore,
    ): AutoBackupUseCase = AutoBackupUseCase(repository, realSaveAccess, backupStore)

    @Provides
    fun provideRestoreSaveVersionUseCase(
        repository: SaveRepository,
        realSaveAccess: RealSaveAccess,
        backupStore: SaveBackupStore,
    ): RestoreSaveVersionUseCase = RestoreSaveVersionUseCase(repository, realSaveAccess, backupStore)

    @Provides
    fun provideListSaveVersionsUseCase(repository: SaveRepository): ListSaveVersionsUseCase =
        ListSaveVersionsUseCase(repository)

    @Provides
    fun provideRenameSaveSlotUseCase(repository: SaveRepository): RenameSaveSlotUseCase =
        RenameSaveSlotUseCase(repository)

    @Provides
    fun provideDeleteGameUseCase(
        repository: SaveRepository,
        backupStore: SaveBackupStore,
    ): DeleteGameUseCase = DeleteGameUseCase(repository, backupStore)

    @Provides
    fun provideDeleteSaveSlotUseCase(
        repository: SaveRepository,
        backupStore: SaveBackupStore,
    ): DeleteSaveSlotUseCase = DeleteSaveSlotUseCase(repository, backupStore)

    @Provides
    fun provideInspectSaveUseCase(
        realSaveAccess: RealSaveAccess,
        saveEditor: SaveEditor,
    ): InspectSaveUseCase = InspectSaveUseCase(realSaveAccess, saveEditor)

    @Provides
    fun provideEditSaveUseCase(
        repository: SaveRepository,
        realSaveAccess: RealSaveAccess,
        backupStore: SaveBackupStore,
        saveEditor: SaveEditor,
    ): EditSaveUseCase = EditSaveUseCase(repository, realSaveAccess, backupStore, saveEditor)

    @Provides
    fun provideEditPokemonUseCase(
        repository: SaveRepository,
        realSaveAccess: RealSaveAccess,
        backupStore: SaveBackupStore,
        saveEditor: SaveEditor,
        advancedTools: AdvancedTools,
        summaries: SaveSummaryStore,
    ): EditPokemonUseCase =
        EditPokemonUseCase(repository, realSaveAccess, backupStore, saveEditor, advancedTools, summaries = summaries)

    @Provides
    fun provideDepositPokemonUseCase(
        repository: SaveRepository,
        realSaveAccess: RealSaveAccess,
        backupStore: SaveBackupStore,
        saveEditor: SaveEditor,
        bankRepository: BankRepository,
    ): DepositPokemonUseCase =
        DepositPokemonUseCase(repository, realSaveAccess, backupStore, saveEditor, bankRepository)

    @Provides
    fun provideWithdrawPokemonUseCase(
        repository: SaveRepository,
        realSaveAccess: RealSaveAccess,
        backupStore: SaveBackupStore,
        saveEditor: SaveEditor,
        bankRepository: BankRepository,
        summaries: SaveSummaryStore,
    ): WithdrawPokemonUseCase = WithdrawPokemonUseCase(
        repository,
        realSaveAccess,
        backupStore,
        saveEditor,
        bankRepository,
        summaries = summaries,
    )

    @Provides
    fun provideTransferPokemonUseCase(
        repository: SaveRepository,
        realSaveAccess: RealSaveAccess,
        backupStore: SaveBackupStore,
        saveEditor: SaveEditor,
        summaries: SaveSummaryStore,
    ): TransferPokemonUseCase =
        TransferPokemonUseCase(repository, realSaveAccess, backupStore, saveEditor, summaries = summaries)
}
