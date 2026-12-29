package com.mackodes.yggdrasilcore

import com.mackodes.yggdrasilcore.armors.ArmorsModule
import com.mackodes.yggdrasilcore.artifacts.ArtifactsModule
import com.mackodes.yggdrasilcore.bosses.BossesModule
import com.mackodes.yggdrasilcore.mobs.MobsModule
import com.mackodes.yggdrasilcore.core.command.RootCommandRegistrar
import com.mackodes.yggdrasilcore.core.config.ConfigManager
import com.mackodes.yggdrasilcore.core.config.MessageService
import com.mackodes.yggdrasilcore.core.config.PluginKeys
import com.mackodes.yggdrasilcore.core.database.DatabaseConfig
import com.mackodes.yggdrasilcore.core.database.DatabaseManager
import com.mackodes.yggdrasilcore.core.database.PlayerProfileCache
import com.mackodes.yggdrasilcore.core.database.PlayerProfileRepository
import com.mackodes.yggdrasilcore.core.database.ProfileLifecycleListener
import com.mackodes.yggdrasilcore.core.hooks.HookRegistry
import com.mackodes.yggdrasilcore.core.model.DisplayEntityRigProvider
import com.mackodes.yggdrasilcore.core.model.VanillaItemModelProvider
import com.mackodes.yggdrasilcore.core.module.BonusModifierService
import com.mackodes.yggdrasilcore.core.module.BossEntityTag
import com.mackodes.yggdrasilcore.core.module.DoubleJumpService
import com.mackodes.yggdrasilcore.core.module.ItemGrantRegistry
import com.mackodes.yggdrasilcore.core.module.ModuleRegistry
import com.mackodes.yggdrasilcore.core.module.ProfileSectionRegistry
import com.mackodes.yggdrasilcore.core.ui.MenuManager
import com.mackodes.yggdrasilcore.races.RacesModule
import com.mackodes.yggdrasilcore.talismans.TalismansModule
import com.mackodes.yggdrasilcore.vaults.VaultsModule
import com.mackodes.yggdrasilcore.weapons.WeaponsModule
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import org.bukkit.plugin.java.JavaPlugin
import org.bukkit.scheduler.BukkitTask

class YggdrasilCorePlugin : JavaPlugin() {
    lateinit var keys: PluginKeys
        private set
    lateinit var configManager: ConfigManager
        private set
    lateinit var messages: MessageService
        private set
    lateinit var databaseManager: DatabaseManager
        private set
    lateinit var profileRepository: PlayerProfileRepository
        private set
    lateinit var profileCache: PlayerProfileCache
        private set
    lateinit var hooks: HookRegistry
        private set
    lateinit var itemModelProvider: VanillaItemModelProvider
        private set
    lateinit var displayRigProvider: DisplayEntityRigProvider
        private set
    lateinit var menuManager: MenuManager
        private set
    lateinit var bonusService: BonusModifierService
        private set
    lateinit var doubleJumpService: DoubleJumpService
        private set
    lateinit var itemGrantRegistry: ItemGrantRegistry
        private set
    lateinit var bossEntityTag: BossEntityTag
        private set
    lateinit var profileSections: ProfileSectionRegistry
        private set
    lateinit var moduleRegistry: ModuleRegistry
        private set
    lateinit var pluginScope: CoroutineScope
        private set
    var racesModule: RacesModule? = null
        private set
    var vaultsModule: VaultsModule? = null
        private set
    var armorsModule: ArmorsModule? = null
        private set
    var weaponsModule: WeaponsModule? = null
        private set
    var mobsModule: MobsModule? = null
        private set

    private var autosaveTask: BukkitTask? = null

    override fun onEnable() {
        keys = PluginKeys(this)
        configManager = ConfigManager(dataFolder, { path -> getResource(path) }, logger)
        configManager.load(ConfigManager.CORE_CONFIG)
        configManager.load(ConfigManager.MESSAGES_CONFIG)
        messages = MessageService(configManager)

        val dbConfig = DatabaseConfig.fromConfig(
            configManager.coreConfig().getConfigurationSection("database"),
            dataFolder,
        )
        databaseManager = DatabaseManager(dbConfig)
        databaseManager.migrate()

        pluginScope = CoroutineScope(SupervisorJob() + databaseManager.ioDispatcher)
        profileRepository = PlayerProfileRepository(databaseManager)
        profileCache = PlayerProfileCache(profileRepository, pluginScope, logger)

        hooks = HookRegistry(this)
        hooks.initialize()

        itemModelProvider = VanillaItemModelProvider(configManager)
        displayRigProvider = DisplayEntityRigProvider(keys, itemModelProvider)
        menuManager = MenuManager(this)
        bonusService = BonusModifierService()
        doubleJumpService = DoubleJumpService(this)
        itemGrantRegistry = ItemGrantRegistry()
        bossEntityTag = BossEntityTag(keys)
        profileSections = ProfileSectionRegistry()
        moduleRegistry = ModuleRegistry(configManager, logger)

        server.pluginManager.registerEvents(ProfileLifecycleListener(profileCache), this)
        server.pluginManager.registerEvents(menuManager, this)
        server.pluginManager.registerEvents(doubleJumpService, this)

        menuManager.start(configManager.coreConfig().getLong("ui.menu-tick-interval-ticks", 2L))
        doubleJumpService.start()
        startAutosave(dbConfig.autosaveIntervalSeconds)

        server.onlinePlayers.forEach { player ->
            profileCache.loadAsync(player.uniqueId)
        }

        registerFeatureModules()
        RootCommandRegistrar(this).register()
        moduleRegistry.enableAll()

        logger.info("YggdrasilCore v${pluginMeta.version} enabled (${databaseManager.dialect}).")
    }

    override fun onDisable() {
        autosaveTask?.cancel()
        autosaveTask = null
        if (::moduleRegistry.isInitialized) {
            moduleRegistry.disableAll()
        }
        if (::doubleJumpService.isInitialized) {
            doubleJumpService.stop()
        }
        if (::menuManager.isInitialized) {
            menuManager.stop()
        }
        if (::hooks.isInitialized) {
            hooks.shutdown()
        }
        if (::profileCache.isInitialized) {
            profileCache.flushAllSync()
        }
        if (::pluginScope.isInitialized) {
            pluginScope.cancel()
        }
        if (::databaseManager.isInitialized) {
            databaseManager.close()
        }
    }

    fun reloadPlugin(): Int {
        configManager.reloadAll()
        menuManager.start(configManager.coreConfig().getLong("ui.menu-tick-interval-ticks", 2L))
        val interval = configManager.coreConfig().getLong("database.autosave-interval-seconds", 300L)
        startAutosave(interval.coerceAtLeast(30L))
        return moduleRegistry.reloadAll()
    }

    private fun registerFeatureModules() {
        val races = RacesModule(this).also { racesModule = it }
        val vaults = VaultsModule(this).also { vaultsModule = it }
        val armors = ArmorsModule(this).also { armorsModule = it }
        val weapons = WeaponsModule(this).also { weaponsModule = it }
        val mobs = MobsModule(this).also { mobsModule = it }
        moduleRegistry.register(races)
        moduleRegistry.register(TalismansModule(this))
        moduleRegistry.register(ArtifactsModule(this))
        moduleRegistry.register(vaults)
        moduleRegistry.register(armors)
        moduleRegistry.register(weapons)
        moduleRegistry.register(BossesModule(this))
        moduleRegistry.register(mobs)
    }

    private fun startAutosave(intervalSeconds: Long) {
        autosaveTask?.cancel()
        val ticks = intervalSeconds * 20L
        autosaveTask = server.scheduler.runTaskTimer(
            this,
            Runnable { profileCache.flushDirtyAsync() },
            ticks,
            ticks,
        )
    }
}
