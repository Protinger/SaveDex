package com.savedex.core.pkhexbridge

import com.savedex.core.domain.AdvancedTools
import com.savedex.core.domain.SaveEditor
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
abstract class PkhexBridgeModule {
    @Binds
    @Singleton
    abstract fun saveEditor(impl: PkhexSaveEditor): SaveEditor

    @Binds
    @Singleton
    abstract fun advancedTools(impl: PkhexAdvancedTools): AdvancedTools
}
