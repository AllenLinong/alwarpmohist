package com.alwarp.integration;

import com.alwarp.ALwarp;
import com.alwarp.api.ALwarpApi;
import com.alwarp.model.Landmark;
import com.alwarp.util.TextStyleUtil;
import org.bukkit.World;
import xyz.jpenilla.squaremap.api.BukkitAdapter;
import xyz.jpenilla.squaremap.api.Key;
import xyz.jpenilla.squaremap.api.LayerProvider;
import xyz.jpenilla.squaremap.api.MapWorld;
import xyz.jpenilla.squaremap.api.Point;
import xyz.jpenilla.squaremap.api.Squaremap;
import xyz.jpenilla.squaremap.api.SquaremapProvider;
import xyz.jpenilla.squaremap.api.marker.Marker;
import xyz.jpenilla.squaremap.api.marker.MarkerOptions;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;

public final class SquaremapIntegration {
    private static final Key LAYER_KEY = Key.of("alwarp_landmarks");
    private static final Key ICON_KEY = Key.of("alwarp_landmark_icon");
    private final ALwarp plugin;
    private final List<MapWorld> registeredWorlds = new ArrayList<>();
    private Squaremap squaremap;
    private boolean registeredIcon;

    public SquaremapIntegration(ALwarp plugin) {
        this.plugin = plugin;
    }

    public void register() {
        try {
            squaremap = SquaremapProvider.get();
            registerCustomIcon();
            for (World world : plugin.getServer().getWorlds()) {
                squaremap.getWorldIfEnabled(BukkitAdapter.worldIdentifier(world)).ifPresent(mapWorld -> {
                    if (!mapWorld.layerRegistry().hasEntry(LAYER_KEY)) {
                        mapWorld.layerRegistry().register(LAYER_KEY, new LandmarkLayer(world.getName()));
                        registeredWorlds.add(mapWorld);
                    }
                });
            }
            if (registeredWorlds.isEmpty()) {
                plugin.getLogger().warning("squaremap is enabled, but no mapped worlds accepted the ALwarp landmark layer");
            } else {
                plugin.getLogger().info("Registered ALwarp landmark layer on " + registeredWorlds.size() + " mapped world(s)");
            }
        } catch (RuntimeException exception) {
            plugin.getLogger().warning("Could not register squaremap landmark layer: " + exception.getMessage());
        }
    }

    public void close() {
        if (squaremap == null) return;
        for (MapWorld world : registeredWorlds) {
            try {
                if (world.layerRegistry().hasEntry(LAYER_KEY)) world.layerRegistry().unregister(LAYER_KEY);
            } catch (RuntimeException ignored) {
            }
        }
        registeredWorlds.clear();
        if (registeredIcon && squaremap.iconRegistry().hasEntry(ICON_KEY)) {
            squaremap.iconRegistry().unregister(ICON_KEY);
            registeredIcon = false;
        }
    }

    private final class LandmarkLayer implements LayerProvider {
        private final String worldName;

        private LandmarkLayer(String worldName) {
            this.worldName = worldName;
        }

        @Override
        public String getLabel() {
            return "ALwarp Landmarks";
        }

        @Override
        public int layerPriority() {
            return 50;
        }

        @Override
        public Collection<Marker> getMarkers() {
            List<Marker> markers = new ArrayList<>();
            for (Landmark landmark : plugin.getLandmarkManager().getAllLandmarks()) {
                if (!worldName.equalsIgnoreCase(landmark.getWorld())) continue;
                String serverName = landmark.getServerName();
                if (serverName != null && !serverName.isBlank()
                        && !serverName.equalsIgnoreCase(plugin.getServerId())) continue;
                ALwarpApi.RatingDisplay rating = plugin.getApi().getRatingDisplay(landmark);
                String tooltip = "\u5730\u6807\u540d\u5b57\uff1a" + styledHtml(landmark.getName(), landmark.getNameColor(), landmark.isNameBold())
                        + "<br>\u5730\u6807\u4ecb\u7ecd\uff1a<br>" + styledHtml(landmark.getDescription(), landmark.getDescriptionColor(), landmark.isDescriptionBold())
                        + "<br>\u5730\u6807\u8bc4\u5206\uff1a" + formatScore(rating.average()) + "/" + rating.maxScore()
                        + "<br>\u5730\u6807\u62e5\u6709\u8005\uff1a" + escapeHtml(landmark.getOwnerName());
                Marker marker;
                if (registeredIcon) {
                    int size = Math.max(8, Math.min(128, plugin.getConfig().getInt("squaremap.landmark-icon-size", 32)));
                    marker = Marker.icon(Point.of(landmark.getX(), landmark.getZ()), ICON_KEY, size);
                } else {
                    marker = Marker.circle(Point.of(landmark.getX(), landmark.getZ()), 4);
                }
                markers.add(marker.markerOptions(MarkerOptions.builder()
                        .strokeColor(java.awt.Color.ORANGE)
                        .fillColor(java.awt.Color.ORANGE)
                        .clickTooltip(tooltip)
                        .hoverTooltip(tooltip)));
            }
            return markers;
        }
    }

    private static String escapeHtml(String value) {
        if (value == null) return "";
        return value.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
                .replace("\"", "&quot;").replace("'", "&#39;").replace("\n", "<br>");
    }
    private static String formatScore(double score) {
        double rounded = Math.round(score * 10.0) / 10.0;
        if (rounded == Math.floor(rounded)) return Long.toString((long) rounded);
        return String.format(java.util.Locale.ROOT, "%.1f", rounded);
    }


    private void registerCustomIcon() {
        String configuredPath = plugin.getConfig().getString("squaremap.landmark-icon", "");
        if (configuredPath == null || configuredPath.isBlank()) return;
        File folder = plugin.getDataFolder().toPath().toAbsolutePath().normalize().toFile();
        File iconDirectory = new File(folder, "squaremap_icons");
        if (!iconDirectory.exists() && !iconDirectory.mkdirs()) {
            plugin.getLogger().warning("Could not create squaremap_icons directory");
            return;
        }
        File imageFile = new File(iconDirectory, new File(configuredPath).getName()).toPath().toAbsolutePath().normalize().toFile();
        if (!imageFile.toPath().startsWith(iconDirectory.toPath())) {
            plugin.getLogger().warning("squaremap icon must be inside plugins/ALwarp/squaremap_icons");
            return;
        }
        try {
            BufferedImage image = ImageIO.read(imageFile);
            if (image == null) throw new IOException("Invalid PNG image");
            if (squaremap.iconRegistry().hasEntry(ICON_KEY)) {
                plugin.getLogger().warning("squaremap icon key alwarp_landmark_icon is already registered");
                return;
            }
            squaremap.iconRegistry().register(ICON_KEY, image);
            registeredIcon = true;
        } catch (IOException | RuntimeException exception) {
            plugin.getLogger().warning("Could not load squaremap icon: " + exception.getMessage());
        }
    }

    private static String styledHtml(String value, String style, boolean bold) {
        String raw = stripFormattingPreservingWhitespace(value);
        String normalized = TextStyleUtil.normalizeStyle(style);
        if (normalized != null && normalized.toLowerCase(java.util.Locale.ROOT).startsWith("gradient:")) {
            String[] stops = normalized.substring("gradient:".length()).split(":");
            if (stops.length >= 2) return gradientHtml(raw, stops, bold);
        }
        String plain = escapeHtml(raw).replace("\n", "<br>");
        String color = null;
        if (normalized != null && normalized.matches("(?i)^#[0-9a-f]{6}$")) color = normalized;
        else if (normalized != null && normalized.matches("(?i)^&[0-9a-f]$")) color = legacyColor(normalized.charAt(1));
        if (color == null && !bold) return plain;
        StringBuilder css = new StringBuilder();
        if (color != null) css.append("color:").append(color).append(';');
        if (bold) css.append("font-weight:bold;");
        return "<span style=\"" + css + "\">" + plain + "</span>";
    }

    private static String gradientHtml(String text, String[] stops, boolean bold) {
        int[][] colors = new int[stops.length][3];
        for (int index = 0; index < stops.length; index++) {
            String hex = stops[index].startsWith("#") ? stops[index].substring(1) : stops[index];
            if (!hex.matches("(?i)[0-9a-f]{6}")) return escapeHtml(text).replace("\n", "<br>");
            colors[index] = new int[] {
                    Integer.parseInt(hex.substring(0, 2), 16),
                    Integer.parseInt(hex.substring(2, 4), 16),
                    Integer.parseInt(hex.substring(4, 6), 16)
            };
        }
        int visible = (int) text.chars().filter(character -> character != '\n' && character != '\r').count();
        StringBuilder html = new StringBuilder();
        int position = 0;
        for (int offset = 0; offset < text.length();) {
            int character = text.codePointAt(offset);
            offset += Character.charCount(character);
            if (character == '\n') {
                html.append("<br>");
                continue;
            }
            if (character == '\r') continue;
            double progress = visible <= 1 ? 0.0 : (double) position / (visible - 1);
            double scaled = progress * (colors.length - 1);
            int stop = Math.min((int) Math.floor(scaled), colors.length - 2);
            double local = scaled - stop;
            int red = (int) Math.round(colors[stop][0] + (colors[stop + 1][0] - colors[stop][0]) * local);
            int green = (int) Math.round(colors[stop][1] + (colors[stop + 1][1] - colors[stop][1]) * local);
            int blue = (int) Math.round(colors[stop][2] + (colors[stop + 1][2] - colors[stop][2]) * local);
            html.append("<span style=\"color:#")
                    .append(String.format(java.util.Locale.ROOT, "%02x%02x%02x", red, green, blue));
            if (bold) html.append(";font-weight:bold");
            html.append("\">").append(escapeHtml(new String(Character.toChars(character)))).append("</span>");
            position++;
        }
        return html.toString();
    }
    private static String stripFormattingPreservingWhitespace(String value) {
        if (value == null || value.isEmpty()) return "";
        return value.replaceAll("(?i)§x(§[0-9a-f]){6}|&x(&[0-9a-f]){6}|&#[0-9a-f]{6}|(?i)[&§][0-9a-fk-or]|<[^>]+>", "");
    }
    private static String legacyColor(char code) {
        return switch (Character.toLowerCase(code)) {
            case '0' -> "#000000"; case '1' -> "#0000aa"; case '2' -> "#00aa00";
            case '3' -> "#00aaaa"; case '4' -> "#aa0000"; case '5' -> "#aa00aa";
            case '6' -> "#ffaa00"; case '7' -> "#aaaaaa"; case '8' -> "#555555";
            case '9' -> "#5555ff"; case 'a' -> "#55ff55"; case 'b' -> "#55ffff";
            case 'c' -> "#ff5555"; case 'd' -> "#ff55ff"; case 'e' -> "#ffff55";
            case 'f' -> "#ffffff"; default -> null;
        };
    }
}
