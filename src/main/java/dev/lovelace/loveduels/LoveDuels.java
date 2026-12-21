package dev.lovelace.loveduels;

import dev.lovelace.loveduels.command.DuelCommand;
import dev.lovelace.loveduels.command.LoveDuelsAdminCommand;
import dev.lovelace.loveduels.core.DuelManager;
import dev.lovelace.loveduels.gui.GuiListener;
import dev.lovelace.loveduels.gui.PostDuelSummaryGUI;
import dev.lovelace.loveduels.integration.LoveDuelsPlaceholderExpansion;
import dev.lovelace.loveduels.integration.PayoutListener;
import dev.lovelace.loveduels.match.Match;
import dev.lovelace.loveduels.match.MatchEndReason;
import dev.lovelace.loveduels.match.MatchProtectionListener;
import dev.lovelace.loveduels.match.spear.SpearDuelListener;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

public final class LoveDuels extends JavaPlugin {

    private DuelManager duelManager;

    @Override
    public void onEnable() {
        // Apply the bundled style update before any module reads its documents.
        try {
            Class.forName("dev.lovelace.lovecore.gui.GuiStyles")
                    .getMethod("migrate", org.bukkit.plugin.java.JavaPlugin.class).invoke(null, this);
        } catch (java.lang.reflect.InvocationTargetException error) {
            throw new IllegalStateException("Обновление оформления остановлено; проверьте конфиги и резервные копии", error.getCause());
        } catch (ReflectiveOperationException error) {
            getLogger().warning("Оформление не обновлено: обновите LoveCore. Причина: " + error);
        }

        saveDefaultConfig();
        dev.lovelace.loveduels.gui.HeadsConfig.load(this);
        dev.lovelace.loveduels.util.Lang.load(this);

        this.duelManager = new DuelManager(this);

        duelManager.getMatchManager().setPostDuelSummaryOpener(res -> {
            Bukkit.getScheduler().runTask(this, () -> {
                Player p1 = Bukkit.getPlayer(res.player1Id());
                Player p2 = Bukkit.getPlayer(res.player2Id());
                if (p1 != null && p1.isOnline()) {
                    new PostDuelSummaryGUI(p1, res, duelManager).open();
                }
                if (p2 != null && p2.isOnline()) {
                    new PostDuelSummaryGUI(p2, res, duelManager).open();
                }
            });
        });

        var pm = getServer().getPluginManager();
        PayoutListener payoutListener = new PayoutListener(this, duelManager.getEconomyBridge());
        pm.registerEvents(payoutListener, this);
        dev.lovelace.loveduels.integration.StatsPreloadListener statsPreload =
                new dev.lovelace.loveduels.integration.StatsPreloadListener(duelManager.getPlayerStorage());
        pm.registerEvents(statsPreload, this);
        statsPreload.preloadOnlinePlayers();
        payoutListener.deliverToOnlinePlayers();
        pm.registerEvents(new GuiListener(), this);
        pm.registerEvents(new MatchProtectionListener(
                this,
                duelManager.getMatchManager(),
                duelManager.getSpectatorManager(),
                duelManager.getMatchManager().getPostMatchGuard()
        ), this);
        pm.registerEvents(new SpearDuelListener(
                duelManager.getMatchManager(),
                duelManager.getMatchManager().getSpearItem(),
                duelManager.getMatchManager().getChargeHandler(),
                duelManager.getMatchManager().getStaminaHandler()
        ), this);
        pm.registerEvents(duelManager.getSpectatorManager().getZoneGuard(), this);

        var duelCmd = getCommand("duel");
        if (duelCmd != null) {
            DuelCommand cmd = new DuelCommand(duelManager);
            duelCmd.setExecutor(cmd);
            duelCmd.setTabCompleter(cmd);
        }

        var adminCmd = getCommand("loveduelsadmin");
        if (adminCmd != null) {
            LoveDuelsAdminCommand cmd = new LoveDuelsAdminCommand(duelManager);
            adminCmd.setExecutor(cmd);
            adminCmd.setTabCompleter(cmd);
            getServer().getPluginManager().registerEvents(cmd, this);
        }

        if (getServer().getPluginManager().isPluginEnabled("PlaceholderAPI")) {
            new LoveDuelsPlaceholderExpansion(this, duelManager.getPlayerStorage(), duelManager.getMatchManager()).register();
            getLogger().info("PlaceholderAPI expansion successfully hooked!");
        }

        getLogger().info("LoveDuels (Paper 1.21.x / Java 25) successfully enabled!");
    }

    @Override
    public void onDisable() {
        if (duelManager != null) {
            // From here on money bookkeeping must be durable before we return: drain the async queue
            duelManager.getEconomyBridge().enterShutdownMode();
            for (Match match : duelManager.getMatchManager().getActiveMatches()) {
                if (match.isEnded()) {
                    // Ended but the delayed cleanup never fires during shutdown: restore now
                    match.restoreNow();
                } else {
                    match.end(null, MatchEndReason.ADMIN_FORCE);
                }
            }
            duelManager.shutdown();
        }
        getLogger().info("LoveDuels successfully disabled.");
    }

    /** Read by LoveCore's {@code /menutest} (reflection, no API dependency). */
    public java.util.Map<String, java.util.function.BiConsumer<org.bukkit.entity.Player, java.util.Set<String>>> menuPreviews() {
        return dev.lovelace.loveduels.gui.DuelMenuPreviews.previews(this);
    }

    public java.util.Map<String, java.util.List<String>> menuPreviewStates() {
        return dev.lovelace.loveduels.gui.DuelMenuPreviews.states();
    }

    public DuelManager getDuelManager() {
        return duelManager;
    }
}
