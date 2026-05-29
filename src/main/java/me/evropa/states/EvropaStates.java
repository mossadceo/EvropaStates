package me.evropa.states;

import me.evropa.states.commands.*;
import me.evropa.states.managers.*;
import me.evropa.states.database.Database;
import me.evropa.states.gui.GuiManager;
import me.evropa.states.integrations.BlueMapIntegration;
import me.evropa.states.integrations.DiscordIntegration;
import me.evropa.states.integrations.LuckPermsIntegration;
import me.evropa.states.integrations.WorldGuardIntegration;
import me.evropa.states.listeners.*;
import org.bukkit.plugin.java.JavaPlugin;

public class EvropaStates extends JavaPlugin {

    private static EvropaStates instance;

    // Managers
    private Database database;
    private StateManager stateManager;
    private ProvinceManager provinceManager;
    private TaxManager taxManager;
    private SpawnManager spawnManager;
    private MarketManager marketManager;
    private SeaTerritoryManager seaTerritoryManager;
    private GuiManager guiManager;
    private EvmcManager evmcManager;

    // Integrations
    private WorldGuardIntegration worldGuardIntegration;
    private LuckPermsIntegration luckPermsIntegration;
    private DiscordIntegration discordIntegration;
    private BlueMapIntegration blueMapIntegration;

    @Override
    public void onEnable() {
        instance = this;
        saveDefaultConfig();

        // Database
        database = new Database(this);
        database.initialize();

        // Integrations (before managers that depend on them)
        worldGuardIntegration = new WorldGuardIntegration(this);
        luckPermsIntegration = new LuckPermsIntegration(this);
        discordIntegration = new DiscordIntegration(this);
        blueMapIntegration = new BlueMapIntegration(this);

        // EVMC.json manager (must be before ProvinceManager)
        evmcManager = new EvmcManager(this);

        // Managers
        stateManager = new StateManager(this);
        provinceManager = new ProvinceManager(this);
        seaTerritoryManager = new SeaTerritoryManager(this);
        taxManager = new TaxManager(this);
        spawnManager = new SpawnManager(this);
        marketManager = new MarketManager(this);
        guiManager = new GuiManager(this);

        // Load data
        stateManager.loadAll();
        provinceManager.loadAll();
        seaTerritoryManager.loadAll();
        spawnManager.loadAll();
        marketManager.loadAll();

        // Register commands
        StateCommand stateCommand = new StateCommand(this);
        getCommand("state").setExecutor(stateCommand);
        getCommand("state").setTabCompleter(stateCommand);
        getCommand("province").setExecutor(new ProvinceCommand(this));
        getCommand("sc").setExecutor(new StateChatCommand(this));
        getCommand("market").setExecutor(new MarketCommand(this));
        getCommand("marketmenu").setExecutor(new MarketMenuCommand(this));
        AdminCommand adminCommand = new AdminCommand(this);
        getCommand("statesadmin").setExecutor(adminCommand);
        getCommand("statesadmin").setTabCompleter(adminCommand);

        // Register listeners
        getServer().getPluginManager().registerEvents(new ProvinceEntryListener(this), this);
        getServer().getPluginManager().registerEvents(new SeaTerritoryBannerListener(this), this);
        getServer().getPluginManager().registerEvents(new GuiClickListener(this), this);
        getServer().getPluginManager().registerEvents(new ChatListener(this), this);
        getServer().getPluginManager().registerEvents(new PlayerJoinListener(this), this);
        var stateCreateGui = new me.evropa.states.gui.StateCreateGui(this);
        getServer().getPluginManager().registerEvents(stateCreateGui, this);
        var balanceGui = new me.evropa.states.gui.BalanceGui(this);
        getServer().getPluginManager().registerEvents(balanceGui, this);
        getServer().getPluginManager().registerEvents(new me.evropa.states.listeners.PlayerQuitListener(this), this);

        // Schedule tax collection
        taxManager.scheduleTaxCollection();

        getLogger().info("EvropaStates enabled successfully!");
    }

    @Override
    public void onDisable() {
        if (taxManager != null) taxManager.cancelScheduled();
        SeaTerritoryBannerListener.clearAll();
        if (database != null) database.close();
        getLogger().info("EvropaStates disabled.");
    }

    public static EvropaStates getInstance() { return instance; }

    public Database getDatabase() { return database; }
    public StateManager getStateManager() { return stateManager; }
    public ProvinceManager getProvinceManager() { return provinceManager; }
    public TaxManager getTaxManager() { return taxManager; }
    public SpawnManager getSpawnManager() { return spawnManager; }
    public MarketManager getMarketManager() { return marketManager; }
    public SeaTerritoryManager getSeaTerritoryManager() { return seaTerritoryManager; }
    public GuiManager getGuiManager() { return guiManager; }
    public EvmcManager getEvmc() { return evmcManager; }
    public WorldGuardIntegration getWorldGuard() { return worldGuardIntegration; }
    public LuckPermsIntegration getLuckPerms() { return luckPermsIntegration; }
    public DiscordIntegration getDiscord() { return discordIntegration; }
    public BlueMapIntegration getBlueMap() { return blueMapIntegration; }
}
