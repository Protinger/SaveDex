package com.savedex.app.launch

import android.app.ActivityManager
import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import com.savedex.core.domain.Emulator
import com.savedex.core.domain.Game
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/** A launch that can run, or a Spanish reason why not. */
sealed interface PreparedLaunch {
    data class Ready(val plan: LaunchPlan, val packageName: String?) : PreparedLaunch
    data class NeedsRom(val system: RomSystem) : PreparedLaunch
    data class Failed(val message: String) : PreparedLaunch
}

/** The Android side of launching: package lookup, intent building, stopping a backgrounded emulator. */
@Singleton
class EmulatorLauncher @Inject constructor(
    @ApplicationContext private val context: Context,
    private val roms: RomLocator,
) {
    fun installedEmulators(): Map<Emulator, String> {
        val pm = context.packageManager
        return Emulator.entries.mapNotNull { emulator ->
            LaunchPlanner.packagesOf(emulator).firstOrNull { isInstalled(pm, it) }?.let { emulator to it }
        }.toMap()
    }

    /** Resolves ROM and emulator without changing anything, so errors surface before a save is swapped. */
    fun prepare(game: Game): PreparedLaunch {
        val system = RomSystem.forGeneration(game.generation)
        val rom = roms.find(game) ?: return PreparedLaunch.NeedsRom(system)
        return when (val plan = LaunchPlanner.plan(system, game.sourceEmulator, rom, installedEmulators())) {
            is LaunchPlan.Failed -> PreparedLaunch.Failed(plan.message)
            is LaunchPlan.Generic -> PreparedLaunch.Ready(plan, null)
            is LaunchPlan.Ready -> PreparedLaunch.Ready(plan, plan.spec.packageName)
        }
    }

    /**
     * Stops the emulator if it sits in the background, so it cannot later write its old in-memory save over the
     * file that was just swapped.
     */
    fun stopBackgroundEmulator(game: Game) {
        val manager = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager ?: return
        val system = RomSystem.forGeneration(game.generation)
        val packages = LaunchPlanner.candidates(system, game.sourceEmulator)
            .flatMap { LaunchPlanner.packagesOf(it) }.distinct()
        packages.forEach { runCatching { manager.killBackgroundProcesses(it) } }
    }

    fun launch(plan: LaunchPlan): Result<Unit> = runCatching {
        when (plan) {
            is LaunchPlan.Ready -> startSpec(plan.spec)
            is LaunchPlan.Generic -> {
                val view = viewIntent(plan.dataUri)
                val chooser = Intent.createChooser(view, "Abrir ROM con…").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                context.startActivity(chooser)
            }
            is LaunchPlan.Failed -> error(plan.message)
        }
    }

    private fun startSpec(spec: LaunchSpec) {
        val exact = buildIntent(spec, withComponent = true)
        try {
            context.startActivity(exact)
        } catch (e: ActivityNotFoundException) {
            // The activity name may differ between builds of the emulator: try the package alone.
            context.startActivity(buildIntent(spec, withComponent = false))
        } catch (e: SecurityException) {
            context.startActivity(buildIntent(spec, withComponent = false))
        }
    }

    private fun buildIntent(spec: LaunchSpec, withComponent: Boolean): Intent {
        val intent = Intent()
        if (withComponent) {
            intent.component = ComponentName(spec.packageName, spec.className)
        } else {
            intent.setPackage(spec.packageName)
        }
        spec.action?.let { intent.action = it }
        if (spec.action == null && !withComponent) intent.action = LaunchPlanner.ACTION_VIEW
        spec.categories.forEach(intent::addCategory)
        spec.extras.forEach { (key, value) -> intent.putExtra(key, value) }
        var flags = Intent.FLAG_ACTIVITY_NEW_TASK
        if (spec.clearTask) flags = flags or Intent.FLAG_ACTIVITY_CLEAR_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        spec.dataUri?.let { data ->
            val uri = Uri.parse(data)
            intent.data = uri
            intent.clipData = ClipData.newRawUri("rom", uri)
            flags = flags or Intent.FLAG_GRANT_READ_URI_PERMISSION
        }
        intent.addFlags(flags)
        return intent
    }

    private fun viewIntent(dataUri: String): Intent {
        val uri = Uri.parse(dataUri)
        return Intent(Intent.ACTION_VIEW).setData(uri).apply {
            clipData = ClipData.newRawUri("rom", uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }

    private fun isInstalled(pm: PackageManager, packageName: String): Boolean =
        runCatching { pm.getPackageInfo(packageName, 0) }.isSuccess
}
