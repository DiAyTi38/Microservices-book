package com.pandora.borrowing.service;

import com.pandora.borrowing.client.dto.FinePolicyResponse;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Fetches and caches the canonical fine policy from fine-penalty-service (S4) so S3 never drifts
 * from S4's app.fine.* configuration (M4). Fails open to the last known policy or defaults if S4
 * is temporarily unreachable during read-only display requests.
 */
@Slf4j
@Component
public class FinePolicyProvider {

    private static final Duration CACHE_TTL = Duration.ofSeconds(60);

    public static final FinePolicyResponse DEFAULT_POLICY = new FinePolicyResponse(
            BorrowingConstants.GRACE_PERIOD_DAYS,
            BorrowingConstants.CARD_LOCK_THRESHOLD_DAYS,
            BorrowingConstants.DAILY_FINE_RATE,
            (int) BorrowingConstants.MAX_FINE_DAYS,
            BorrowingConstants.MAX_FINE_CAP
    );

    private final DownstreamGateway downstreamGateway;
    private final Clock clock;
    private final AtomicReference<CachedPolicy> cache = new AtomicReference<>();

    @Autowired
    public FinePolicyProvider(DownstreamGateway downstreamGateway, Clock clock) {
        this.downstreamGateway = downstreamGateway;
        this.clock = clock;
    }

    private FinePolicyProvider(FinePolicyResponse staticPolicy) {
        this.downstreamGateway = null;
        this.clock = Clock.systemUTC();
        this.cache.set(new CachedPolicy(staticPolicy, Instant.MAX));
    }

    public static FinePolicyProvider defaultStatic() {
        return new FinePolicyProvider(DEFAULT_POLICY);
    }

    public static FinePolicyProvider fixed(FinePolicyResponse policy) {
        return new FinePolicyProvider(policy);
    }

    public FinePolicyResponse getPolicy() {
        CachedPolicy existing = cache.get();
        Instant now = clock.instant();
        if (existing != null && now.isBefore(existing.expiresAt())) {
            return existing.policy();
        }
        if (downstreamGateway == null) {
            return existing != null ? existing.policy() : DEFAULT_POLICY;
        }

        FinePolicyResponse fetched = downstreamGateway.getFinePolicyBestEffort();
        if (fetched != null) {
            cache.set(new CachedPolicy(fetched, now.plus(CACHE_TTL)));
            return fetched;
        }

        if (existing != null) {
            // Extend stale cache briefly to avoid hammering a struggling S4 on every list row
            cache.set(new CachedPolicy(existing.policy(), now.plusSeconds(15)));
            return existing.policy();
        }

        cache.set(new CachedPolicy(DEFAULT_POLICY, now.plusSeconds(15)));
        return DEFAULT_POLICY;
    }

    public void invalidateCache() {
        if (downstreamGateway != null) {
            cache.set(null);
        }
    }

    private record CachedPolicy(FinePolicyResponse policy, Instant expiresAt) {
    }
}
