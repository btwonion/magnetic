@file:Suppress("unused")

package dev.nyon.magnetic

import dev.nyon.konfig.config.config
import dev.nyon.magnetic.common.config.CONFIG_VERSION
import dev.nyon.magnetic.common.config.Config
import dev.nyon.magnetic.common.config.migrate
import dev.nyon.magnetic.config.ConfigCommand
import java.nio.file.Path

/*? if fabric {*/
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents
import net.fabricmc.loader.api.FabricLoader
import net.minecraft.commands.Commands
/*? if <1.21.11 {*/
/*import dev.nyon.magnetic.common.conditions.ConditionType
import dev.nyon.magnetic.config.config
import dev.nyon.magnetic.extensions.getFabricPermissionCheck
*//*?}*/

fun init() {
    initialize(FabricLoader.getInstance().configDir.resolve("magnetic.json"))
    /*? if <1.21.11 {*/
    /*if (config.conditionStatement.references(ConditionType.PERMISSION))
        getFabricPermissionCheck()
    *//*?}*/
    CommandRegistrationCallback.EVENT.register { dispatcher, _, environment ->
        if (environment != Commands.CommandSelection.DEDICATED) return@register
        ConfigCommand.registerCommand(dispatcher)
    }

    /*? if >=26.1.2 {*/ ServerTickEvents.END_LEVEL_TICK /*?} else {*/ /*ServerTickEvents.END_WORLD_TICK *//*?}*/.register { level -> Animation.tick(level) }
}

/*?} else if neoforge {*/
/*import dev.nyon.magnetic.config.screen.generateConfigScreen
import dev.nyon.magnetic.extensions.MAGNETIC_PERMISSION
import net.neoforged.neoforge.server.permission.events.PermissionGatherEvent
import net.minecraft.commands.Commands
import net.neoforged.api.distmarker.Dist
import net.neoforged.fml.ModList
import net.neoforged.fml.ModLoadingContext
import net.neoforged.fml.common.Mod
import net.neoforged.fml.loading.FMLLoader
import net.neoforged.neoforge.client.gui.IConfigScreenFactory
import net.neoforged.neoforge.common.NeoForge
import net.neoforged.neoforge.event.RegisterCommandsEvent
import net.neoforged.neoforge.event.tick.ServerTickEvent

@Mod("magnetic")
object MagneticEntrypoint {
    private val gameDir = /*? if >=1.21.9 {*/ FMLLoader.getCurrent().gameDir /*?} else {*/ /*FMLLoader.getGamePath() *//*?}*/
    private val dist = /*? if >=1.21.9 {*/ FMLLoader.getCurrent().dist /*?} else {*/ /*FMLLoader.getDist() *//*?}*/

    init {
        initialize(gameDir.resolve("config/magnetic.json"))
        NeoForge.EVENT_BUS.addListener<RegisterCommandsEvent> { event ->
            if (event.commandSelection != Commands.CommandSelection.DEDICATED) return@addListener
            ConfigCommand.registerCommand(event.dispatcher)
        }

        NeoForge.EVENT_BUS.addListener<PermissionGatherEvent.Nodes> { event ->
            event.addNodes(MAGNETIC_PERMISSION)
        }

        if (dist == Dist.CLIENT && ModList.get().isLoaded("yet_another_config_lib_v3")) {
            ModLoadingContext.get().registerExtensionPoint(IConfigScreenFactory::class.java) {
                IConfigScreenFactory { _, parent -> generateConfigScreen(parent) }
            }
        }

        NeoForge.EVENT_BUS.addListener<ServerTickEvent.Post> {
            Animation.tick()
        }
    }
}
*//*?}*/

private fun initialize(configPath: Path) {
    config(configPath, CONFIG_VERSION, Config()) { _, element, version ->
        migrate(element, version)
    }
}
