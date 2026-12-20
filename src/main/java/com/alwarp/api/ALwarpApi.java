package com.alwarp.api;

import com.alwarp.ALwarp;
import com.alwarp.model.Landmark;

import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.BiConsumer;
import java.util.function.BiPredicate;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Predicate;

/** Public integration API for ALwarp addons. */
public final class ALwarpApi {
    public record RatingDisplay(double average, int count, int maxScore) {}

    private final ALwarp plugin;
    private final Map<String, Predicate<Landmark>> defaultMenuFilters = new ConcurrentHashMap<>();
    private final Map<String, BiPredicate<Landmark, Landmark>> updateGuards = new ConcurrentHashMap<>();
    private final Map<String, BiConsumer<Landmark, Landmark>> updateListeners = new ConcurrentHashMap<>();
    private final Map<String, Consumer<Landmark>> deleteListeners = new ConcurrentHashMap<>();
    private final Map<String, Function<Landmark, RatingDisplay>> ratingDisplayProviders = new ConcurrentHashMap<>();
    private final Map<String, BiConsumer<org.bukkit.entity.Player, Landmark>> teleportListeners = new ConcurrentHashMap<>();

    public ALwarpApi(ALwarp plugin) {
        this.plugin = plugin;
    }

    public Landmark getLandmark(int id) {
        return plugin.getLandmarkManager().getLandmark(id);
    }

    public CompletableFuture<Landmark> createLandmark(Landmark landmark) {
        CompletableFuture<Landmark> future = new CompletableFuture<>();
        plugin.getLandmarkManager().createLandmark(landmark,
                value -> future.complete(value instanceof Landmark ? (Landmark) value : null));
        return future;
    }

    public CompletableFuture<Landmark> updateLandmark(Landmark landmark) {
        CompletableFuture<Landmark> future = new CompletableFuture<>();
        plugin.getLandmarkManager().updateLandmark(landmark,
                value -> future.complete(value instanceof Landmark ? (Landmark) value : null));
        return future;
    }

    public CompletableFuture<Boolean> deleteLandmark(int id) {
        CompletableFuture<Boolean> future = new CompletableFuture<>();
        plugin.getLandmarkManager().deleteLandmark(id, value -> future.complete(Boolean.TRUE.equals(value)));
        return future;
    }

    public void registerDefaultMenuFilter(String owner, Predicate<Landmark> filter) {
        defaultMenuFilters.put(owner, filter);
    }

    public void registerUpdateGuard(String owner, BiPredicate<Landmark, Landmark> guard) {
        updateGuards.put(owner, guard);
    }

    public void registerUpdateListener(String owner, BiConsumer<Landmark, Landmark> listener) {
        updateListeners.put(owner, listener);
    }

    public void registerDeleteListener(String owner, Consumer<Landmark> listener) {
        deleteListeners.put(owner, listener);
    }

    public void registerRatingDisplayProvider(String owner, Function<Landmark, RatingDisplay> provider) {
        ratingDisplayProviders.put(owner, provider);
    }

    public void registerTeleportListener(String owner, BiConsumer<org.bukkit.entity.Player, Landmark> listener) {
        teleportListeners.put(owner, listener);
    }

    public void unregisterIntegration(String owner) {
        defaultMenuFilters.remove(owner);
        updateGuards.remove(owner);
        updateListeners.remove(owner);
        deleteListeners.remove(owner);
        ratingDisplayProviders.remove(owner);
        teleportListeners.remove(owner);
    }

    public boolean isVisibleInDefaultMenus(Landmark landmark) {
        return defaultMenuFilters.values().stream().allMatch(filter -> filter.test(landmark));
    }

    public boolean canUpdate(Landmark previous, Landmark updated) {
        return updateGuards.values().stream().allMatch(guard -> guard.test(previous, updated));
    }

    public void notifyUpdated(Landmark previous, Landmark updated) {
        updateListeners.values().forEach(listener -> listener.accept(previous, updated));
    }

    public void notifyDeleted(Landmark landmark) {
        deleteListeners.values().forEach(listener -> listener.accept(landmark));
    }

    public RatingDisplay getRatingDisplay(Landmark landmark) {
        for (Function<Landmark, RatingDisplay> provider : ratingDisplayProviders.values()) {
            RatingDisplay display = provider.apply(landmark);
            if (display != null) return display;
        }
        return new RatingDisplay(plugin.getRatingManager().getAverageRating(landmark.getId()),
                plugin.getRatingManager().getRatingCount(landmark.getId()),
                plugin.getRatingManager().getMaxScore());
    }

    public void notifyTeleported(org.bukkit.entity.Player player, Landmark landmark) {
        teleportListeners.values().forEach(listener -> listener.accept(player, landmark));
    }
}
