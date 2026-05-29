package me.evropa.states.integrations;

import com.flowpowered.math.vector.Vector2d;
import com.google.gson.*;
import de.bluecolored.bluemap.api.BlueMapAPI;
import de.bluecolored.bluemap.api.BlueMapMap;
import de.bluecolored.bluemap.api.markers.*;
import de.bluecolored.bluemap.api.math.Color;
import de.bluecolored.bluemap.api.math.Shape;
import me.evropa.states.EvropaStates;
import me.evropa.states.models.Province;
import me.evropa.states.models.SeaTerritory;
import me.evropa.states.models.State;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.logging.Level;
import java.util.stream.Collectors;

/**
 * BlueMap интеграция:
 * - ОТДЕЛЬНЫЙ маркерсет "evropastates" (НЕ трогаем EVMC от BMMarker!)
 * - Нейтральные провинции рисует BMMarker через EVMC — мы их не трогаем
 * - Государственные провинции рисуем поверх на Y=64 с цветом государства
 * - Всё в ОДНОМ потоке — никаких OOM
 */
public class BlueMapIntegration {

    private static final String SET_ID     = "evropastates";
    private static final String SET_LABEL  = "Государства EVROPA";
    private static final float  STATE_Y    = 64f;
    private static final int    LINE_WIDTH = 4;
    private static final int    SEA_CIRCLE_POINTS = 15;
    private static final DateTimeFormatter DATE_FMT =
        DateTimeFormatter.ofPattern("d MMMM yyyy", new java.util.Locale("ru"))
            .withZone(ZoneId.of("Europe/Moscow"));

    private final EvropaStates plugin;
    private volatile BlueMapAPI blueMapApi = null;
    private final Map<String, List<float[]>> polygonCache = new ConcurrentHashMap<>();
    private String worldMapId;

    public BlueMapIntegration(EvropaStates plugin) {
        this.plugin = plugin;
        if (!plugin.getConfig().getBoolean("bluemap.enabled", true)) return;
        if (Bukkit.getPluginManager().getPlugin("BlueMap") == null) {
            plugin.getLogger().info("BlueMap не найден — интеграция отключена.");
            return;
        }

        worldMapId = plugin.getConfig().getString("province-world", "world");
        loadPolygons();

        BlueMapAPI.onEnable(api -> {
            blueMapApi = api;
            plugin.getLogger().info("[BlueMap] API подключён.");
            plugin.getServer().getGlobalRegionScheduler().runDelayed(plugin, t -> refreshAll(), 60L);
        });
        BlueMapAPI.onDisable(api -> blueMapApi = null);
    }

    // ===== ОДИНОЧНОЕ ОБНОВЛЕНИЕ (async — для claim/release) =====

    public void updateProvince(Province province, State state) {
        if (blueMapApi == null) return;
        plugin.getServer().getAsyncScheduler().runNow(plugin, t -> {
            try {
                doUpdate(province, state);
            } catch (Exception e) {
                plugin.getLogger().log(Level.WARNING, "BlueMap updateProvince: " + e.getMessage());
            }
        });
    }

    public void removeProvince(Province province) {
        if (blueMapApi == null) return;
        plugin.getServer().getAsyncScheduler().runNow(plugin, t -> {
            try {
                getMap().ifPresent(map -> {
                    MarkerSet set = map.getMarkerSets().get(SET_ID);
                    if (set != null) {
                        String mid = province.getRegionName().replace("province_", "");
                        set.getMarkers().remove(mid);
                    }
                });
            } catch (Exception e) { /* ignore */ }
        });
    }

    // ===== МАССОВОЕ ОБНОВЛЕНИЕ (один поток) =====

    public void updateAllProvinces(State state) {
        if (blueMapApi == null) return;
        plugin.getServer().getAsyncScheduler().runNow(plugin, t -> {
            try {
                getMap().ifPresent(map -> {
                    MarkerSet set = getOrCreateSet(map);
                    for (Province p : plugin.getProvinceManager().getProvincesOf(state.getId())) {
                        putMarker(set, p, state);
                    }
                });
            } catch (Exception e) {
                plugin.getLogger().log(Level.WARNING, "BlueMap updateAll: " + e.getMessage());
            }
        });
    }

    public void refreshAll() {
        if (blueMapApi == null) return;
        plugin.getServer().getAsyncScheduler().runNow(plugin, t -> {
            plugin.getLogger().info("[BlueMap] Обновление маркеров государств...");
            int updated = 0;
            try {
                var mapOpt = getMap();
                if (mapOpt.isEmpty()) {
                    plugin.getLogger().warning("[BlueMap] Карта '" + worldMapId + "' не найдена!");
                    // Пробуем все карты
                    for (BlueMapMap m : blueMapApi.getMaps()) {
                        plugin.getLogger().info("[BlueMap] Доступная карта: " + m.getId());
                    }
                    return;
                }
                MarkerSet set = getOrCreateSet(mapOpt.get());

                for (Province p : plugin.getProvinceManager().getAllProvinces()) {
                    if (p.getStateId() == null) {
                        removeProvinceMarker(set, p);
                        continue;
                    }
                    State s = plugin.getStateManager().getState(p.getStateId());
                    if (s == null) {
                        removeProvinceMarker(set, p);
                        continue;
                    }
                    putMarker(set, p, s);
                    updated++;
                }
            } catch (Exception e) {
                plugin.getLogger().log(Level.WARNING, "BlueMap refreshAll: " + e.getMessage(), e);
            }
            plugin.getLogger().info("[BlueMap] Обновлено " + updated + " маркеров.");
        });
    }

    public void addSeaTerritory(SeaTerritory st, State state) {
        if (blueMapApi == null) return;
        plugin.getServer().getAsyncScheduler().runNow(plugin, t ->
            getMap().ifPresent(map -> {
                MarkerSet set = getOrCreateSet(map);
                int[] rgb = chatColorToRgb(state.getColor());
                Province province = plugin.getProvinceManager().getProvinceByRegion(st.getRegionName());
                String label = province != null ? province.getName() : "Морская провинция";
                set.getMarkers().put("sea_" + st.getId(), ShapeMarker.builder()
                    .label("⚓ " + state.getName() + " — " + label)
                    .detail(buildSeaDetail(st, state, province))
                    .shape(buildCircleShape(st.getCenterX(), st.getCenterZ(), st.getRadius()), STATE_Y)
                    .lineColor(new Color(rgb[0], rgb[1], rgb[2], 1.0f))
                    .fillColor(new Color(rgb[0], rgb[1], rgb[2], 0.2f))
                    .lineWidth(LINE_WIDTH)
                    .depthTestEnabled(false)
                    .build());
            })
        );
    }

    public void removeSeaTerritory(SeaTerritory st) {
        if (blueMapApi == null) return;
        plugin.getServer().getAsyncScheduler().runNow(plugin, t ->
            getMap().ifPresent(map -> {
                MarkerSet set = map.getMarkerSets().get(SET_ID);
                if (set != null) set.getMarkers().remove("sea_" + st.getId());
            })
        );
    }

    // ===== ВНУТРЕННИЕ =====

    private void doUpdate(Province province, State state) {
        getMap().ifPresent(map -> {
            MarkerSet set = getOrCreateSet(map);
            if (state == null) {
                removeProvinceMarker(set, province);
            } else {
                putMarker(set, province, state);
            }
        });
    }

    private void putMarker(MarkerSet set, Province province, State state) {
        if (province.getType() == Province.Type.SEA) {
            SeaTerritory territory = plugin.getSeaTerritoryManager()
                .getTerritoryByRegion(province.getRegionName());
            if (territory != null) putSeaMarker(set, territory, state);
            return;
        }

        String mid = province.getRegionName().replace("province_", "");
        Shape shape = buildShape(mid);
        if (shape == null) return;
        int[] rgb = chatColorToRgb(state.getColor());
        set.getMarkers().put(mid, ShapeMarker.builder()
            .label(state.getName() + " — " + province.getName())
            .detail(buildProvinceDetail(province, state))
            .shape(shape, STATE_Y)
            .lineColor(new Color(rgb[0], rgb[1], rgb[2], 1.0f))
            .fillColor(new Color(rgb[0], rgb[1], rgb[2], 0.2f))
            .lineWidth(LINE_WIDTH)
            .depthTestEnabled(false)
            .build());
    }

    private void putSeaMarker(MarkerSet set, SeaTerritory st, State state) {
        int[] rgb = chatColorToRgb(state.getColor());
        Province province = plugin.getProvinceManager().getProvinceByRegion(st.getRegionName());
        String label = province != null ? province.getName() : "Морская провинция";
        set.getMarkers().put("sea_" + st.getId(), ShapeMarker.builder()
            .label("⚓ " + state.getName() + " — " + label)
            .detail(buildSeaDetail(st, state, province))
            .shape(buildCircleShape(st.getCenterX(), st.getCenterZ(), st.getRadius()), STATE_Y)
            .lineColor(new Color(rgb[0], rgb[1], rgb[2], 1.0f))
            .fillColor(new Color(rgb[0], rgb[1], rgb[2], 0.2f))
            .lineWidth(LINE_WIDTH)
            .depthTestEnabled(false)
            .build());
    }

    private void removeProvinceMarker(MarkerSet set, Province province) {
        String mid = province.getRegionName().replace("province_", "");
        set.getMarkers().remove(mid);
    }

    // ===== ПОЛИГОНЫ =====

    private void loadPolygons() {
        var bmPlugin = Bukkit.getPluginManager().getPlugin("BMMarker");
        File evmcFile = bmPlugin != null
            ? new File(bmPlugin.getDataFolder(), "data/" + worldMapId + "/EVMC.json")
            : new File(plugin.getDataFolder().getParentFile(), "BMMarker/data/" + worldMapId + "/EVMC.json");

        if (!evmcFile.exists()) {
            plugin.getLogger().warning("[BlueMap] EVMC.json не найден: " + evmcFile.getPath());
            return;
        }
        try (Reader r = new InputStreamReader(new FileInputStream(evmcFile), StandardCharsets.UTF_8)) {
            JsonObject root = JsonParser.parseReader(r).getAsJsonObject();
            JsonObject markers = root.getAsJsonObject("markers");
            if (markers == null) return;
            int n = 0;
            for (Map.Entry<String, JsonElement> entry : markers.entrySet()) {
                JsonObject marker = entry.getValue().getAsJsonObject();
                JsonObject attrs = marker.getAsJsonObject("attributes");
                if (attrs == null || !attrs.has("ADD_EDGE")) continue;
                JsonArray edges = attrs.getAsJsonObject("ADD_EDGE").getAsJsonArray("value");
                List<float[]> pts = new ArrayList<>();
                for (JsonElement e : edges) {
                    String[] p = e.getAsString().split(",");
                    if (p.length >= 2)
                        pts.add(new float[]{Float.parseFloat(p[0].trim()), Float.parseFloat(p[1].trim())});
                }
                if (pts.size() >= 3) { polygonCache.put(entry.getKey(), pts); n++; }
            }
            plugin.getLogger().info("[BlueMap] Загружено " + n + " полигонов.");
        } catch (Exception e) {
            plugin.getLogger().log(Level.SEVERE, "Ошибка загрузки EVMC.json", e);
        }
    }

    private Shape buildShape(String markerId) {
        List<float[]> pts = polygonCache.get(markerId);
        if (pts == null || pts.size() < 3) return null;
        Shape.Builder b = Shape.builder();
        for (float[] p : pts) b.addPoint(new Vector2d(p[0], p[1]));
        return b.build();
    }

    private Shape buildCircleShape(double centerX, double centerZ, int radius) {
        Shape.Builder builder = Shape.builder();
        for (int i = 0; i < SEA_CIRCLE_POINTS; i++) {
            double angle = (Math.PI * 2.0D * i) / SEA_CIRCLE_POINTS;
            builder.addPoint(new Vector2d(
                centerX + Math.cos(angle) * radius,
                centerZ + Math.sin(angle) * radius
            ));
        }
        return builder.build();
    }

    private String buildProvinceDetail(Province province, State state) {
        return applyDetailTemplate(
            plugin.getConfig().getStringList("bluemap.details.province-owned"),
            province, state, null
        );
    }

    private String buildSeaDetail(SeaTerritory territory, State state, Province province) {
        return applyDetailTemplate(
            plugin.getConfig().getStringList("bluemap.details.sea-owned"),
            province, state, territory
        );
    }

    private String applyDetailTemplate(
        List<String> template, Province province, State state, SeaTerritory territory
    ) {
        List<String> lines = template == null || template.isEmpty() || isLegacyDetailTemplate(template)
            ? defaultDetailTemplate(territory != null)
            : template;
        return lines.stream()
            .map(line -> replacePlaceholders(line, province, state, territory))
            .collect(Collectors.joining("<br/>"));
    }

    private boolean isLegacyDetailTemplate(List<String> template) {
        return template.stream().noneMatch(line ->
            line.contains("{state_treasury}") || line.contains("{member_count}"))
            || template.stream().anyMatch(line ->
                line.contains("{state} ()") || line.contains("На" + "ция") || line.contains("Городской" + " налог"));
    }

    private List<String> defaultDetailTemplate(boolean sea) {
        if (sea) {
            return List.of(
                "<b>{state}</b>",
                "{motd}",
                "────────────",
                "Основан: {created}",
                "Казна: {state_treasury}",
                "Тип: Морская территория",
                "────────────",
                "Глава: {leader}",
                "Граждане ({member_count}): {members}"
            );
        }
        return List.of(
            "<b>{state}</b>",
            "{motd}",
            "────────────",
            "Основан: {created}",
            "Казна: {state_treasury}",
            "Тип: {province_type}",
            "────────────",
            "Глава: {leader}",
            "Мэр: {mayor}",
            "Граждане ({member_count}): {members}"
        );
    }

    private String replacePlaceholders( String line, Province province, State state, SeaTerritory territory) {
        String leader = Bukkit.getOfflinePlayer(state.getLeader()).getName();
        String mayor = province != null && province.getMayorId() != null
            ? Bukkit.getOfflinePlayer(province.getMayorId()).getName() : "Нет";
        String members = state.getAllMembers().stream()
            .map(u -> {
                String name = Bukkit.getOfflinePlayer(u).getName();
                return name != null ? name : u.toString().substring(0, 8);
            })
            .collect(Collectors.joining(", "));
        String motd = state.getMotd().isEmpty() ? "" : state.getMotd();
        long created = province != null ? province.getCreatedAt() : state.getCreatedAt();
        String stateTreasury = formatCompactMoney(state.getTreasuryDiamondOre());
        String memberCount = String.valueOf(state.getAllMembers().size());

        return line
            .replace("{state}", state.getName())
            .replace("{province}", province != null ? province.getName() : "Морская провинция")
            .replace("{leader}", leader != null ? leader : "?")
            .replace("{mayor}", mayor != null ? mayor : "Нет")
            .replace("{members}", members)
            .replace("{member_count}", memberCount)
            .replace("{state_treasury}", stateTreasury)
            .replace("{motd}", motd)
            .replace("{province_type}", province != null && plugin.getProvinceManager().isColony(province)
                ? "Колония" : "Обычная провинция")
            .replace("{radius}", territory != null ? String.valueOf(territory.getRadius()) : "")
            .replace("{tax}", territory != null ? String.valueOf(territory.getWeeklyTax(plugin))
                : province != null ? String.valueOf(province.getWeeklyTax(plugin)) : "")
            .replace("{tax_percent}", territory != null ? String.valueOf(territory.getWeeklyTax(plugin))
                : province != null ? String.valueOf(province.getWeeklyTax(plugin)) : "")
            .replace("{created}", DATE_FMT.format(Instant.ofEpochMilli(created)));
    }

    private String formatCompactMoney(long amount) {
        if (Math.abs(amount) >= 1_000_000) {
            return trimCompact(amount / 1_000_000.0D) + "м";
        }
        if (Math.abs(amount) >= 1_000) {
            return trimCompact(amount / 1_000.0D) + "к";
        }
        return Long.toString(amount);
    }

    private String trimCompact(double value) {
        String text = String.format(java.util.Locale.US, "%.2f", value);
        while (text.contains(".") && text.endsWith("0")) {
            text = text.substring(0, text.length() - 1);
        }
        if (text.endsWith(".")) text = text.substring(0, text.length() - 1);
        return text;
    }

    private MarkerSet getOrCreateSet(BlueMapMap map) {
        return map.getMarkerSets().computeIfAbsent(SET_ID, id ->
            MarkerSet.builder().label(SET_LABEL).toggleable(true).defaultHidden(false).build());
    }

    private Optional<BlueMapMap> getMap() {
        if (blueMapApi == null) return Optional.empty();
        // Пробуем точное имя, потом ищем содержащее
        Optional<BlueMapMap> m = blueMapApi.getMap(worldMapId);
        if (m.isPresent()) return m;
        return blueMapApi.getMaps().stream()
            .filter(mp -> mp.getId().contains(worldMapId)).findFirst();
    }


    private int[] chatColorToRgb(ChatColor c) {
        return switch (c) {
            case RED          -> new int[]{255, 85,  85 };
            case DARK_RED     -> new int[]{170, 0,   0  };
            case GOLD         -> new int[]{255, 170, 0  };
            case YELLOW       -> new int[]{255, 255, 85 };
            case GREEN        -> new int[]{85,  255, 85 };
            case DARK_GREEN   -> new int[]{0,   170, 0  };
            case AQUA         -> new int[]{85,  255, 255};
            case DARK_AQUA    -> new int[]{0,   170, 170};
            case BLUE         -> new int[]{85,  85,  255};
            case DARK_BLUE    -> new int[]{0,   0,   170};
            case LIGHT_PURPLE -> new int[]{255, 85,  255};
            case DARK_PURPLE  -> new int[]{170, 0,   170};
            case WHITE        -> new int[]{255, 255, 255};
            case GRAY         -> new int[]{170, 170, 170};
            case DARK_GRAY    -> new int[]{85,  85,  85 };
            default           -> new int[]{100, 180, 255};
        };
    }

    public boolean isEnabled() { return blueMapApi != null; }
}
