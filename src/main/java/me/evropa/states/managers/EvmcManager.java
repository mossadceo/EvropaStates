package me.evropa.states.managers;

import com.google.gson.*;
import me.evropa.states.EvropaStates;
import me.evropa.states.models.Province;
import me.evropa.states.models.State;
import org.bukkit.Bukkit;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.logging.Level;
import java.util.stream.Collectors;

/**
 * Единственная точка взаимодействия с EVMC.json.
 *
 * ПРАВИЛА (НИКОГДА НЕ НАРУШАТЬ):
 *  - Поля "id" и "Label" в маркере НИКОГДА не изменяются.
 *  - Для редактирования описания провинции используется ТОЛЬКО поле "Detail".
 *  - Нейтральная провинция: Detail = "<markerId> Нейтральная территория"
 *    (markerId = ключ в объекте markers, например "42" → "42 Нейтральная территория")
 *
 * Нейтральные параметры (задаются в EVMC.json BMMarker):
 *   Line-width  3
 *   Line-color  0 0 0 1
 *   Fill-color  0 0 0 0.2
 */
public class EvmcManager {

    private static final DateTimeFormatter DATE_FMT =
        DateTimeFormatter.ofPattern("d MMMM yyyy", new java.util.Locale("ru"))
            .withZone(ZoneId.of("Europe/Kiev"));

    private final EvropaStates plugin;
    private File evmcFile;

    public EvmcManager(EvropaStates plugin) {
        this.plugin = plugin;
        resolveFile();
    }

    // ───────────────────────── ИНИЦИАЛИЗАЦИЯ ────────────────────────────────

    private void resolveFile() {
        String worldName = plugin.getConfig().getString("province-world", "world");
        var bmPlugin = Bukkit.getPluginManager().getPlugin("BMMarker");
        File bmDataFolder = bmPlugin != null
            ? bmPlugin.getDataFolder()
            : new File(plugin.getDataFolder().getParentFile(), "BMMarker");
        evmcFile = new File(bmDataFolder, "data/" + worldName + "/EVMC.json");
    }

    public boolean isAvailable() {
        return evmcFile != null && evmcFile.exists();
    }

    public File getEvmcFile() {
        return evmcFile;
    }

    // ───────────────────────── ПУБЛИЧНЫЕ МЕТОДЫ ─────────────────────────────

    /**
     * Обновляет Detail провинции при захвате государством.
     * ID и Label НИКОГДА не меняются.
     *
     * @param province  захватываемая провинция
     * @param state     государство-владелец
     */
    public void updateProvinceDetail(Province province, State state) {
        String markerId = extractMarkerId(province.getRegionName());
        String detail = buildStateDetail(province, state);
        writeDetail(markerId, detail);
    }

    /**
     * Сбрасывает Detail провинции до нейтрального состояния.
     * Нейтральный Detail: "<markerId> Нейтральная территория"
     *
     * @param province  освобождаемая провинция
     */
    public void resetProvinceToNeutral(Province province) {
        String markerId = extractMarkerId(province.getRegionName());
        String detail = markerId + " Нейтральная территория";
        writeDetail(markerId, detail);
    }

    /**
     * Читает Label маркера из EVMC.json по ID маркера.
     * Используется при синхронизации для получения названия провинции.
     *
     * @param markerId  ключ маркера (например, "42")
     * @return Label или markerId если не найден
     */
    public String readLabel(String markerId) {
        JsonObject markers = readMarkers();
        if (markers == null || !markers.has(markerId)) return markerId;
        JsonObject marker = markers.getAsJsonObject(markerId);
        JsonObject attrs = marker.getAsJsonObject("attributes");
        if (attrs == null || !attrs.has("LABEL")) return markerId;
        return attrs.getAsJsonObject("LABEL").get("value").getAsString();
    }

    /**
     * Читает Detail маркера из EVMC.json.
     *
     * @param markerId  ключ маркера
     * @return текущий Detail или null если не задан
     */
    public String readDetail(String markerId) {
        JsonObject markers = readMarkers();
        if (markers == null || !markers.has(markerId)) return null;
        JsonObject marker = markers.getAsJsonObject(markerId);
        JsonObject attrs = marker.getAsJsonObject("attributes");
        if (attrs == null || !attrs.has("DETAIL")) return null;
        JsonElement detailElem = attrs.getAsJsonObject("DETAIL").get("value");
        return detailElem != null && !detailElem.isJsonNull() ? detailElem.getAsString() : null;
    }

    // ───────────────────────── ВНУТРЕННИЕ МЕТОДЫ ────────────────────────────

    /**
     * Записывает Detail для маркера в EVMC.json.
     * ТОЛЬКО поле Detail изменяется — ID и Label остаются нетронутыми.
     */
    private void writeDetail(String markerId, String detail) {
        if (!isAvailable()) {
            plugin.getLogger().warning("[EVMC] Файл EVMC.json не найден: " + (evmcFile != null ? evmcFile.getPath() : "null"));
            return;
        }

        plugin.getServer().getAsyncScheduler().runNow(plugin, t -> {
            try {
                JsonObject root = readRoot();
                if (root == null) {
                    plugin.getLogger().warning("[EVMC] Не удалось прочитать EVMC.json");
                    return;
                }

                JsonObject markers = root.getAsJsonObject("markers");
                if (markers == null || !markers.has(markerId)) {
                    plugin.getLogger().warning("[EVMC] Маркер не найден: " + markerId);
                    return;
                }

                JsonObject marker = markers.getAsJsonObject(markerId);
                JsonObject attrs = marker.getAsJsonObject("attributes");
                if (attrs == null) {
                    plugin.getLogger().warning("[EVMC] У маркера " + markerId + " нет attributes");
                    return;
                }

                // Создаём или обновляем DETAIL — ТОЛЬКО этот атрибут!
                JsonObject detailObj;
                if (attrs.has("DETAIL")) {
                    detailObj = attrs.getAsJsonObject("DETAIL");
                } else {
                    detailObj = new JsonObject();
                    attrs.add("DETAIL", detailObj);
                }
                detailObj.addProperty("value", detail);

                // Сохраняем файл (атомарно через tmp-файл)
                writeRoot(root);

                plugin.getLogger().info("[EVMC] Detail обновлён для маркера " + markerId + ": " + detail);

            } catch (Exception e) {
                plugin.getLogger().log(Level.SEVERE, "[EVMC] Ошибка записи Detail для маркера " + markerId, e);
            }
        });
    }

    private JsonObject readRoot() {
        if (!isAvailable()) return null;
        try (Reader r = new InputStreamReader(new FileInputStream(evmcFile), StandardCharsets.UTF_8)) {
            return JsonParser.parseReader(r).getAsJsonObject();
        } catch (Exception e) {
            plugin.getLogger().log(Level.SEVERE, "[EVMC] Ошибка чтения EVMC.json", e);
            return null;
        }
    }

    private JsonObject readMarkers() {
        JsonObject root = readRoot();
        if (root == null) return null;
        return root.getAsJsonObject("markers");
    }

    /** Атомарная запись: пишем в .tmp, потом переименовываем. */
    private void writeRoot(JsonObject root) throws IOException {
        Gson gson = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();
        Path tmp = evmcFile.toPath().resolveSibling(evmcFile.getName() + ".tmp");
        try (Writer w = new OutputStreamWriter(new FileOutputStream(tmp.toFile()), StandardCharsets.UTF_8)) {
            gson.toJson(root, w);
        }
        Files.move(tmp, evmcFile.toPath(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
    }

    // ───────────────────────── ВСПОМОГАТЕЛЬНЫЕ ──────────────────────────────

    /**
     * Извлекает ID маркера из имени WG-региона.
     * "province_42" → "42"
     */
    public static String extractMarkerId(String regionName) {
        if (regionName.startsWith("province_")) {
            return regionName.substring("province_".length());
        }
        return regionName;
    }

    /**
     * Формирует Detail для занятой государством провинции.
     * Содержит название государства, провинции, главу, мэра и участников.
     */
    private String buildStateDetail(Province province, State state) {
        String leader = Bukkit.getOfflinePlayer(state.getLeader()).getName();
        String mayor = province.getMayorId() != null
            ? Bukkit.getOfflinePlayer(province.getMayorId()).getName() : "Нет";
        String members = state.getAllMembers().stream()
            .map(u -> { String n = Bukkit.getOfflinePlayer(u).getName(); return n != null ? n : "?"; })
            .collect(Collectors.joining(", "));

        StringBuilder sb = new StringBuilder();
        sb.append("<b>").append(state.getName()).append("</b><br/>");
        sb.append("Провинция ").append(province.getName()).append("<br/>");
        sb.append("───────────────<br/>");
        sb.append("Основан: ").append(DATE_FMT.format(Instant.ofEpochMilli(state.getCreatedAt()))).append("<br/>");
        sb.append("───────────────<br/>");
        sb.append("Глава: ").append(leader != null ? leader : "?").append("<br/>");
        sb.append("───────────────<br/>");
        sb.append("Мэр: ").append(mayor != null ? mayor : "Нет").append("<br/>");
        sb.append("───────────────<br/>");
        sb.append("Жители: ").append(members);
        if (!state.getMotd().isEmpty()) {
            sb.append("<br/>───────────────<br/>").append(state.getMotd());
        }
        return sb.toString();
    }
}
