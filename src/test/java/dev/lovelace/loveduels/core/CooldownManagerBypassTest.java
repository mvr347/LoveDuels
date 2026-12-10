package dev.lovelace.loveduels.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.UUID;
import org.junit.jupiter.api.Test;

class CooldownManagerBypassTest {
    private final UUID a = UUID.randomUUID();
    private final UUID b = UUID.randomUUID();

    @Test
    void challengeCooldownWaitsWithoutBypass() {
        CooldownManager cm = new CooldownManager();
        cm.setChallengeCooldown(a, b, 600, false);
        assertTrue(cm.getChallengeRemainingSeconds(a, b, false) > 0);
    }

    @Test
    void bypassNeitherWaitsNorStartsChallengeCooldown() {
        CooldownManager cm = new CooldownManager();
        cm.setChallengeCooldown(a, b, 600, false);
        assertEquals(0, cm.getChallengeRemainingSeconds(a, b, true));
        UUID c = UUID.randomUUID();
        cm.setChallengeCooldown(a, c, 600, true);
        assertEquals(0, cm.getChallengeRemainingSeconds(a, c, false), "bypass must not stamp a cooldown");
    }

    @Test
    void royalTicketCooldownFollowsTheSameRules() {
        CooldownManager cm = new CooldownManager();
        cm.setRoyalTicketCooldown(a, 3600, false);
        assertTrue(cm.getRoyalTicketRemainingSeconds(a, false) > 0);
        assertEquals(0, cm.getRoyalTicketRemainingSeconds(a, true));
        cm.setRoyalTicketCooldown(b, 3600, true);
        assertEquals(0, cm.getRoyalTicketRemainingSeconds(b, false));
    }
}
