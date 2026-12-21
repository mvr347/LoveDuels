package dev.lovelace.loveduels.gui;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.BiConsumer;
import dev.lovelace.loveduels.LoveDuels;
import dev.lovelace.loveduels.core.ChallengeMode;
import dev.lovelace.loveduels.match.MatchEndReason;
import dev.lovelace.loveduels.match.MatchResult;
import org.bukkit.entity.Player;

/**
 * Menus offered to LoveCore's {@code /menutest}. Openers only open a menu: LoveCore shows a read-only copy, so buttons
 * never act. The stake confirmation and readiness screens need a live duel request and are not listed.
 */
public final class DuelMenuPreviews {

    private static final List<String> MODES = List.of("training", "normal", "royal");
    private static final List<String> OUTCOMES = List.of("win", "lose", "draw");

    private DuelMenuPreviews() {
    }

    public static Map<String, BiConsumer<Player, Set<String>>> previews(LoveDuels plugin) {
        Map<String, BiConsumer<Player, Set<String>>> menus = new LinkedHashMap<>();
        menus.put("main", (p, s) -> new MainMenuGUI(p, plugin.getDuelManager()).open());
        menus.put("mode", (p, s) -> new ChallengeModeGUI(p, plugin.getDuelManager()).open());
        menus.put("players", (p, s) -> new PlayerSelectGUI(p, plugin.getDuelManager(), mode(s)).open());
        // The viewer stands in for the opponent: nothing is sent, the copy is read-only.
        menus.put("setup", (p, s) -> new DuelSetupGUI(p, p, plugin.getDuelManager(), mode(s)).open());
        menus.put("kits", (p, s) -> new KitSelectGUI(p, plugin.getDuelManager(), kit -> { }).open());
        menus.put("spectate", (p, s) -> new SpectateListGUI(p, plugin.getDuelManager()).open());
        menus.put("royal", (p, s) -> new RoyalDuelGUI(p, plugin.getDuelManager()).open());
        menus.put("leaderboard", (p, s) -> new LeaderboardGUI(p, plugin.getDuelManager()).open());
        menus.put("confirmbet", (p, s) -> new ConfirmBetGUI(p, 1_000L, 10, () -> { }, () -> { }).open());
        menus.put("summary", (p, s) -> new PostDuelSummaryGUI(p, result(p, s), plugin.getDuelManager()).open());
        return menus;
    }

    public static Map<String, List<String>> states() {
        return Map.of("players", MODES, "setup", MODES, "summary", OUTCOMES);
    }

    private static ChallengeMode mode(Set<String> states) {
        if (states.contains("training")) return ChallengeMode.TRAINING;
        return states.contains("royal") ? ChallengeMode.ROYAL : ChallengeMode.NORMAL;
    }

    private static MatchResult result(Player viewer, Set<String> states) {
        UUID me = viewer.getUniqueId();
        UUID other = UUID.randomUUID();
        boolean draw = states.contains("draw");
        boolean lose = states.contains("lose");
        UUID winner = draw ? null : lose ? other : me;
        UUID loser = draw ? null : lose ? me : other;
        return new MatchResult(UUID.randomUUID(), me, other, winner, loser, MatchEndReason.values()[0], 95L,
                24.0, 17.5, 3, 2, draw || lose ? 0L : 2_000L, draw || lose ? 0 : 15, lose ? 15 : 0, false);
    }
}
