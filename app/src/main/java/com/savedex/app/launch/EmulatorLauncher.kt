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
import kotlinx.coroutines.delay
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
    fun prepare(game: Game, gameCode: String?): PreparedLaunch {
        val system = RomSystem.forGeneration(game.generation)
        val found = roms.find(game, gameCode) ?: return PreparedLaunch.NeedsRom(system)
        val installed = installedEmulators()
        val target = LaunchPlanner.candidates(system, game.sourceEmulator).firstNotNullOfOrNull { installed[it] }
        val rom = found.path?.takeIf { found.documentUri == null }?.let { found.copy(documentUri = roms.uriFor(it, target)) } ?: found
        return when (val plan = LaunchPlanner.plan(system, game.sourceEmulator, rom, installed)) {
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

    suspend fun launch(plan: LaunchPlan): Result<Unit> = runCatching {
        when (plan) {
            is LaunchPlan.Ready -> {
                if (plan.spec.opensMainFirst) openMain(plan.spec.packageName)
                startSpec(plan.spec)
            }
            is LaunchPlan.Generic -> {
                val view = viewIntent(plan.dataUri)
                val chooser = Intent.createChooser(view, "Abrir ROM con…").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                context.startActivity(chooser)
            }
            is LaunchPlan.Failed -> error(plan.message)
        }
    }

    private suspend fun openMain(packageName: String) {
        val main = context.packageManager.getLaunchIntentForPackage(packageName) ?: return
        context.startActivity(main.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK))
        context.startActivity(Intent(context, HoldActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        delay(MAIN_WINDOW_MS)
    }

    private fun startSpec(spec: LaunchSpec) {
        val exact = buildIntent(spec, withComponent = true)
        try {
            context.startActivity(exact)
        } catch (e: ActivityNotFoundException) {
            // The activity name may differ between builds of the emulator: try the package alone.
            context.startActivity(buildIntent(spec, withComponent = false))
        } catch (e: SecurityException) {
            // SaveDex cannot lend access to that file. The emulator usually has its own, to the folder of its games.
            context.startActivity(buildIntent(spec, withComponent = true, lendAccess = false))
        }
    }

    private fun buildIntent(spec: LaunchSpec, withComponent: Boolean, lendAccess: Boolean = true): Intent {
        val intent = Intent()
        if (withComponent) {
            intent.component = ComponentName(spec.packageName, activityOf(spec))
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
            if (lendAccess) {
                intent.clipData = ClipData.newRawUri("rom", uri)
                flags = flags or Intent.FLAG_GRANT_READ_URI_PERMISSION
            }
        }
        intent.addFlags(flags)
        return intent
    }

    /** The activity of [spec] as the installed build names it: versions of one emulator move it between packages. */
    private fun activityOf(spec: LaunchSpec): String {
        val names = runCatching {
            context.packageManager.getPackageInfo(spec.packageName, PackageManager.GET_ACTIVITIES)
                .activities.orEmpty().filter { it.exported }.map { it.name }
        }.getOrDefault(emptyList())
        return LaunchPlanner.matchActivity(spec.className, names)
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

    private companion object {
        const val MAIN_WINDOW_MS = 1_000L
    }
}
