package com.alwarp.util;

import com.alwarp.ALwarp;
import com.alwarp.model.Landmark;

import java.time.Duration;
import java.time.Instant;

public record LandmarkRenewal(int periodDays, int extraDays, double periodCost) {
    public static LandmarkRenewal from(ALwarp plugin) {
        var config = plugin.getConfig();
        return new LandmarkRenewal(Math.max(1, config.getInt("landmark.expiration.days", 30)),
                Math.max(0, config.getInt("landmark.expiration.max_renewal_extra_days", 30)),
                Math.max(0, config.getDouble("landmark.expiration.renew_cost", 1000.0)));
    }

    public Instant effectiveExpiration(Landmark landmark) {
        if (landmark.getExpirationAt() != null) return landmark.getExpirationAt().toInstant();
        return landmark.getCreatedAt() == null ? null
                : landmark.getCreatedAt().toInstant().plus(Duration.ofDays(periodDays));
    }

    public long limitDays() { return (long) periodDays + extraDays; }

    public long addedDays(int periods) { return (long) periodDays * periods; }

    public double totalCost(int periods) { return periodCost * periods; }

    public Instant expirationAfter(Instant now, Instant expiration, int periods) {
        Instant base = expiration != null && expiration.isAfter(now) ? expiration : now;
        return base.plus(Duration.ofDays(addedDays(periods)));
    }

    public boolean permits(Instant now, Instant expiration, int periods) {
        return periods > 0 && expirationAfter(now, expiration, periods - 1)
                .isBefore(now.plus(Duration.ofDays(limitDays())));
    }
}
