package com.alwarp.manager;

import com.alwarp.ALwarp;
import com.alwarp.model.Landmark;
import com.alwarp.manager.TaxManager.PaymentReceipt;
import com.alwarp.util.MessageUtil;
import com.alwarp.util.TextStyleUtil;
import com.google.common.io.ByteArrayDataOutput;
import com.google.common.io.ByteStreams;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.event.player.PlayerTeleportEvent;
import org.bukkit.util.Vector;

import java.time.Duration;
import java.lang.reflect.Method;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 传送管理器。处理延迟传送、倒计时、伤害取消。
 *
 * 延迟优先级（取最小值）：alwarp.delay.bypass > alwarp.delay.<N> > 默认配置
 */
public class TeleportManager {

    private final ALwarp plugin;
    private final Map<UUID, TeleportTask> activeTasks = new ConcurrentHashMap<>();

    public TeleportManager(ALwarp plugin) {
        this.plugin = plugin;
    }

    /**
     * 发起延迟传送。
     * @return true=已开始倒计时, false=已立即传送
     */
    public boolean requestTeleport(Player player, Landmark landmark) {
        if (plugin.getLandmarkManager().isExpired(landmark)) {
            boolean serverAdmin = player.isOp() || player.hasPermission("alwarp.admin");
            boolean ownerOrManager = player.getUniqueId().equals(landmark.getOwnerUuid())
                    || plugin.getManagerManager().isManagerCached(landmark.getId(), player.getUniqueId());
            boolean blockManaged = plugin.getConfig().getBoolean(
                    "landmark.expiration.block_owner_manager_teleport", true);
            if (!serverAdmin && (!ownerOrManager || blockManaged)) {
                player.sendMessage(plugin.getMessageUtil().get("teleport_landmark_expired"));
                return false;
            }
        }
        if (!plugin.canAccessLandmarkServer(player, landmark)) {
            player.sendMessage(plugin.getMessageUtil().get("server_permission_denied"));
            return false;
        }
        if (!plugin.canTeleportLandmark(player, landmark)) {
            player.sendMessage(plugin.getMessageUtil().get("teleport_others_denied"));
            return false;
        }
        if (plugin.getBlacklistManager().isBlacklisted(landmark.getId(), player.getUniqueId())) {
            player.sendMessage(plugin.getMessageUtil().get("landmark_blacklisted"));
            return false;
        }
        int delay = getTeleportDelay(player);

        if (delay <= 0) {
            doTeleport(player, landmark);
            return false;
        }

        // 取消已有任务
        cancelTeleport(player);

        // 启动倒计时
        int taskId = plugin.getScheduler().runTaskTimerAtEntity(player, new Runnable() {
            int remaining = delay;

            @Override
            public void run() {
                remaining--;
                if (remaining <= 0) {
                    cancelTeleport(player);
                    doTeleport(player, landmark);
                } else {
                    player.sendMessage(plugin.getMessageUtil().get(
                            "teleport_countdown", "%d", String.valueOf(remaining)));
                }
            }
        }, 20L, 20L); // 1秒后首次执行，避免和初始提示同时刷屏

        activeTasks.put(player.getUniqueId(), new TeleportTask(taskId));
        player.sendMessage(plugin.getMessageUtil().get("teleport_countdown", "%d", String.valueOf(delay)));
        return true;
    }

    /**
     * 取消传送倒计时。
     */
    public void cancelTeleport(Player player) {
        TeleportTask task = activeTasks.remove(player.getUniqueId());
        if (task != null) {
            plugin.getScheduler().cancelTask(task.taskId);
        }
    }

    public boolean hasPendingTeleport(UUID uuid) {
        return activeTasks.containsKey(uuid);
    }

    public boolean isRemoteLandmark(Landmark landmark) {
        String serverName = landmark.getServerName();
        return serverName != null
                && !serverName.isBlank()
                && !serverName.equalsIgnoreCase(plugin.getServerId());
    }

    public boolean canReachLandmark(Landmark landmark) {
        if (!isRemoteLandmark(landmark)) return true;
        return plugin.getRedisManager() != null
                && plugin.getRedisManager().isEnabled()
                && plugin.getRedisManager().isServerOnline(landmark.getServerName());
    }

    // ─── 内部方法 ───

    private void doTeleport(Player player, Landmark landmark) {
        if (!plugin.canAccessLandmarkServer(player, landmark)) {
            player.sendMessage(plugin.getMessageUtil().get("server_permission_denied"));
            return;
        }
        if (!plugin.canTeleportLandmark(player, landmark)) {
            player.sendMessage(plugin.getMessageUtil().get("teleport_others_denied"));
            return;
        }
        if (plugin.getBlacklistManager().isBlacklisted(landmark.getId(), player.getUniqueId())) {
            player.sendMessage(plugin.getMessageUtil().get("landmark_blacklisted"));
            return;
        }
        if (isRemoteLandmark(landmark)) {
            doCrossServerTeleport(player, landmark);
            return;
        }

        PaymentReceipt payment = plugin.getTaxManager().reservePayment(player, landmark);
        if (payment == null) {
            player.sendMessage(plugin.getMessageUtil().get("no_money"));
            return;
        }

        World world = plugin.getServer().getWorld(landmark.getWorld());
        if (world == null) {
            plugin.getTaxManager().refundPayment(player, payment);
            player.sendMessage(plugin.getMessageUtil().get("landmark_not_found"));
            return;
        }
        org.bukkit.Location loc = new org.bukkit.Location(
                world,
                landmark.getX() + 0.5, landmark.getY(), landmark.getZ() + 0.5
        );
        teleportToLocation(player, loc, landmark, payment);
    }

    private void doCrossServerTeleport(Player player, Landmark landmark) {
        if (!canReachLandmark(landmark)) {
            player.sendMessage(plugin.getMessageUtil().get("server_offline"));
            return;
        }

        plugin.getRedisManager().sendTeleportRequest(player.getUniqueId(), player.getName(), landmark);
        ByteArrayDataOutput out = ByteStreams.newDataOutput();
        out.writeUTF("Connect");
        out.writeUTF(landmark.getServerName());
        player.sendPluginMessage(plugin, "BungeeCord", out.toByteArray());
        player.sendMessage(plugin.getMessageUtil().get("cross_server_teleport",
                "%server%", plugin.getServerDisplayName(landmark.getServerName())));
    }

    public void teleportToLocation(Player player, org.bukkit.Location location,
                                   Landmark landmark, PaymentReceipt payment) {
        player.setFallDistance(0.0F);
        player.setVelocity(new Vector());

        if (plugin.getScheduler().isFolia()) {
            player.teleportAsync(location, PlayerTeleportEvent.TeleportCause.PLUGIN)
                    .thenAccept(success -> plugin.runAtPlayer(player,
                            () -> completeTeleport(player, landmark, payment, success)));
            return;
        }

        boolean success = player.teleport(location, PlayerTeleportEvent.TeleportCause.PLUGIN);
        completeTeleport(player, landmark, payment, success);
    }

    public void completeTeleport(Player player, Landmark landmark, PaymentReceipt payment, boolean success) {
        if (!success) {
            plugin.getTaxManager().refundPayment(player, payment);
            player.sendMessage(plugin.getMessageUtil().get("teleport_failed_refunded"));
            return;
        }

        showArrivalTitle(player, landmark);
        plugin.getApi().notifyTeleported(player, landmark);

        plugin.getTaxManager().finalizePaymentAsync(player, landmark, payment, paid -> {
            if (!paid) {
                if (player.isOnline()) {
                    player.sendMessage(plugin.getMessageUtil().get("payment_failed"));
                }
                return;
            }

            if (payment.charged() && player.isOnline()) {
                player.sendMessage(plugin.getMessageUtil().get("payment_success"));
            }
            plugin.getLandmarkManager().incrementVisitCount(player.getUniqueId(), landmark.getId());
        });
    }

    private void showArrivalTitle(Player player, Landmark landmark) {
        if (!plugin.getConfig().getBoolean("landmark.arrival_title.enabled", true)) return;

        int titleLimit = plugin.getConfig().getInt("landmark.arrival_title.title_max_characters", 32);
        int subtitleLimit = plugin.getConfig().getInt("landmark.arrival_title.subtitle_max_characters", 64);
        String landmarkName = truncateVisible(landmark.getName(), titleLimit);
        String playerName = truncateVisible(player.getName(), subtitleLimit);

        String styledLandmark = TextStyleUtil.render(landmarkName, landmark.getNameColor(), landmark.isNameBold());
        String titleText = plugin.getMessageUtil().get("teleport_arrival_title",
                "%landmark%", styledLandmark);
        String subtitleText = plugin.getMessageUtil().get("teleport_arrival_subtitle",
                "%player%", playerName,
                "%landmark%", styledLandmark);

        String titleStr = truncateLegacy(titleText, titleLimit);
        String subtitleStr = truncateLegacy(subtitleText, subtitleLimit);
        int fadeInTicks = Math.max(0, plugin.getConfig().getInt("landmark.arrival_title.fade_in_ticks", 10));
        int stayTicks = Math.max(1, plugin.getConfig().getInt("landmark.arrival_title.stay_ticks", 50));
        int fadeOutTicks = Math.max(0, plugin.getConfig().getInt("landmark.arrival_title.fade_out_ticks", 2));

        // Mohist（Forge 混合端）的 Adventure showTitle 实现可能无法正确转发到客户端，导致到达地标后不显示标题。
        // 回退到 Spigot 原生 sendTitle，该方法在所有 Bukkit 服务端上都能可靠发送标题数据包。
        // Paper/Purpur/Folia 保持使用 Adventure showTitle，行为不变。
        if (plugin.getScheduler().isMohist() || !showAdventureTitle(
                player, titleStr, subtitleStr, fadeInTicks, stayTicks, fadeOutTicks)) {
            player.sendTitle(titleStr, subtitleStr, fadeInTicks, stayTicks, fadeOutTicks);
        }
    }

    private boolean showAdventureTitle(Player player, String titleText, String subtitleText,
                                       int fadeInTicks, int stayTicks, int fadeOutTicks) {
        if (!MessageUtil.isAdventureAvailable()) return false;
        try {
            Class<?> serializerClass = Class.forName(
                    "net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer");
            Object serializer = serializerClass.getMethod("legacySection").invoke(null);
            Method deserialize = serializer.getClass().getMethod("deserialize", String.class);
            Object titleComponent = deserialize.invoke(serializer, titleText);
            Object subtitleComponent = deserialize.invoke(serializer, subtitleText);

            Class<?> componentClass = Class.forName("net.kyori.adventure.text.Component");
            Class<?> timesClass = Class.forName("net.kyori.adventure.title.Title$Times");
            Object times = timesClass.getMethod("times", Duration.class, Duration.class, Duration.class)
                    .invoke(null,
                            Duration.ofMillis(fadeInTicks * 50L),
                            Duration.ofMillis(stayTicks * 50L),
                            Duration.ofMillis(fadeOutTicks * 50L));

            Class<?> titleClass = Class.forName("net.kyori.adventure.title.Title");
            Object title = titleClass.getMethod("title", componentClass, componentClass, timesClass)
                    .invoke(null, titleComponent, subtitleComponent, times);
            player.getClass().getMethod("showTitle", titleClass).invoke(player, title);
            return true;
        } catch (ReflectiveOperationException | LinkageError ignored) {
            return false;
        }
    }

    private String truncateLegacy(String text, int maxVisibleCharacters) {
        if (maxVisibleCharacters <= 0) return text;
        String plain = TextStyleUtil.stripUserFormatting(text);
        if (plain.codePointCount(0, plain.length()) <= maxVisibleCharacters) return text;
        return MessageUtil.colorize(truncateVisible(plain, Math.max(1, maxVisibleCharacters - 1)) + "\u2026");
    }

    private String truncateVisible(String text, int maxCharacters) {
        if (text == null || text.isEmpty()) return "";
        if (maxCharacters <= 0) return text;
        int count = text.codePointCount(0, text.length());
        if (count <= maxCharacters) return text;
        int end = text.offsetByCodePoints(0, Math.max(1, maxCharacters - 1));
        return text.substring(0, end) + "\u2026";
    }

    /**
     * 根据权限获取传送延迟（秒），取最小值。0=立即。
     */
    private int getTeleportDelay(Player player) {
        if (player.hasPermission("alwarp.delay.bypass")) return 0;

        int min = Integer.MAX_VALUE;
        for (org.bukkit.permissions.PermissionAttachmentInfo perm : player.getEffectivePermissions()) {
            String node = perm.getPermission();
            if (node.startsWith("alwarp.delay.")) {
                try {
                    int n = Integer.parseInt(node.substring("alwarp.delay.".length()));
                    if (n < min) min = n;
                } catch (NumberFormatException ignored) {}
            }
        }
        if (min != Integer.MAX_VALUE) return min;
        return plugin.getConfig().getInt("landmark.teleport_delay", 3);
    }

    private record TeleportTask(int taskId) {}
}
