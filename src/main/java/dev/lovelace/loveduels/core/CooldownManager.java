package dev.lovelace.loveduels.core;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;

import java.time.Duration;
import java.util.UUID;

/**
 * Manages challenge cooldowns between pairs of players and royal duel ticket cooldowns.
 */
public final class CooldownManager {

    /**
     * The value of a cooldown entry is its own deadline in epoch millis, so the entry lives exactly until then.
     * A fixed expireAfterWrite cut configured cooldowns short (a 24 h ticket cooldown vanished after 2 h).
     */
    private static <K> com.github.benmanes.caffeine.cache.Expiry<K, Long> untilDeadline() {
        return new com.github.benmanes.caffeine.cache.Expiry<>() {
            private long remainingNanos(Long deadline) {
                return java.util.concurrent.TimeUnit.MILLISECONDS.toNanos(Math.max(0L, deadline - System.currentTimeMillis()));
            }

            @Override
            public long expireAfterCreate(K key, Long deadline, long currentTime) {
                return remainingNanos(deadline);
            }

            @Override
            public long expireAfterUpdate(K key, Long deadline, long currentTime, long currentDuration) {
                return remainingNanos(deadline);
            }

            @Override
            public long expireAfterRead(K key, Long deadline, long currentTime, long currentDuration) {
                return currentDuration;
            }
        };
    }

    private final Cache<String, Long> challengeCooldowns = Caffeine.newBuilder()
            .expireAfter(CooldownManager.<String>untilDeadline())
            .maximumSize(50000)
            .build();

    private final Cache<UUID, Long> royalTicketCooldowns = Caffeine.newBuilder()
            .expireAfter(CooldownManager.<UUID>untilDeadline())
            .maximumSize(10000)
            .build();

    private final Cache<UUID, BloodRevengeOffer> bloodRevengeOffers = Caffeine.newBuilder()
            .expireAfterWrite(Duration.ofMinutes(2))
            .maximumSize(5000)
            .build();

    private final Cache<String, Integer> rematchChainCounts = Caffeine.newBuilder()
            .expireAfterWrite(Duration.ofMinutes(30))
            .maximumSize(20000)
            .build();

    public record BloodRevengeOffer(
            UUID challengerId,
            UUID targetId,
            long moneyBet,
            int honorBet,
            DuelType type,
            String kitId,
            boolean royal,
            long expiresAtMs
    ) {
        public boolean isExpired() {
            return System.currentTimeMillis() > expiresAtMs;
        }
    }

    private static String pairKey(UUID a, UUID b) {
        if (a == null || b == null) return "null";
        String sa = a.toString();
        String sb = b.toString();
        return sa.compareTo(sb) <= 0 ? sa + ":" + sb : sb + ":" + sa;
    }

    public int getRematchCount(UUID a, UUID b) {
        Integer c = rematchChainCounts.getIfPresent(pairKey(a, b));
        return c == null ? 0 : c;
    }

    public boolean canRematch(UUID a, UUID b, int maxRematches) {
        if (maxRematches <= 0) return false;
        return getRematchCount(a, b) < maxRematches;
    }

    public void incrementRematch(UUID a, UUID b) {
        String key = pairKey(a, b);
        Integer cur = rematchChainCounts.getIfPresent(key);
        rematchChainCounts.put(key, (cur == null ? 0 : cur) + 1);
    }

    public void clearRematchChain(UUID a, UUID b) {
        rematchChainCounts.invalidate(pairKey(a, b));
    }

    public long getChallengeRemainingSeconds(UUID sender, UUID target) {
        String key = sender.toString() + ":" + target.toString();
        Long expiry = challengeCooldowns.getIfPresent(key);
        if (expiry == null) return 0;
        long diff = expiry - System.currentTimeMillis();
        if (diff <= 0) {
            challengeCooldowns.invalidate(key);
            return 0;
        }
        return (diff + 999) / 1000;
    }

    /** Same as above, but a bypassing player (resolved by the caller on the main thread) never waits. */
    public long getChallengeRemainingSeconds(UUID sender, UUID target, boolean bypass) {
        return bypass ? 0 : getChallengeRemainingSeconds(sender, target);
    }

    /** A bypassing player neither waits nor starts a cooldown, so losing bypass later is not punished. */
    public void setChallengeCooldown(UUID sender, UUID target, long durationSeconds, boolean bypass) {
        if (!bypass) setChallengeCooldown(sender, target, durationSeconds);
    }

    public void setChallengeCooldown(UUID sender, UUID target, long durationSeconds) {
        if (durationSeconds <= 0) return;
        String key = sender.toString() + ":" + target.toString();
        challengeCooldowns.put(key, System.currentTimeMillis() + (durationSeconds * 1000L));
    }

    public long getRoyalTicketRemainingSeconds(UUID player) {
        Long expiry = royalTicketCooldowns.getIfPresent(player);
        if (expiry == null) return 0;
        long diff = expiry - System.currentTimeMillis();
        if (diff <= 0) {
            royalTicketCooldowns.invalidate(player);
            return 0;
        }
        return (diff + 999) / 1000;
    }

    public long getRoyalTicketRemainingSeconds(UUID player, boolean bypass) {
        return bypass ? 0 : getRoyalTicketRemainingSeconds(player);
    }

    public void setRoyalTicketCooldown(UUID player, long durationSeconds, boolean bypass) {
        if (!bypass) setRoyalTicketCooldown(player, durationSeconds);
    }

    public void setRoyalTicketCooldown(UUID player, long durationSeconds) {
        if (durationSeconds <= 0) return;
        royalTicketCooldowns.put(player, System.currentTimeMillis() + (durationSeconds * 1000L));
    }

    public void putBloodRevenge(BloodRevengeOffer offer) {
        if (offer == null || offer.challengerId() == null) return;
        bloodRevengeOffers.put(offer.challengerId(), offer);
    }

    public BloodRevengeOffer getBloodRevenge(UUID challengerId) {
        BloodRevengeOffer o = bloodRevengeOffers.getIfPresent(challengerId);
        if (o == null) return null;
        if (o.isExpired()) {
            bloodRevengeOffers.invalidate(challengerId);
            return null;
        }
        return o;
    }

    public void clearBloodRevenge(UUID challengerId) {
        if (challengerId != null) bloodRevengeOffers.invalidate(challengerId);
    }

    public static String formatDuration(long totalSeconds) {
        if (totalSeconds <= 0) return "0с";
        long hours = totalSeconds / 3600;
        long minutes = (totalSeconds % 3600) / 60;
        long seconds = totalSeconds % 60;
        StringBuilder sb = new StringBuilder();
        if (hours > 0) sb.append(hours).append("ч ");
        if (minutes > 0 || hours > 0) sb.append(minutes).append("м ");
        if (seconds > 0 || sb.isEmpty()) sb.append(seconds).append("с");
        return sb.toString().trim();
    }
}
