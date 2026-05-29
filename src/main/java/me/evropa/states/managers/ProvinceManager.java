package me.evropa.states.managers;

import com.google.gson.*;
import me.evropa.states.EvropaStates;
import me.evropa.states.models.Province;
import me.evropa.states.models.SeaTerritory;
import me.evropa.states.models.State;
import org.bukkit.Location;
import org.bukkit.entity.Player;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.sql.*;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.logging.Level;
import java.util.stream.Collectors;

public class ProvinceManager {

    private final EvropaStates plugin;
    private final Map<String, Province> provinces = new ConcurrentHashMap<>();
    // regionName -> provinceId
    private final Map<String, String> regionToProvince = new ConcurrentHashMap<>();
    // Кэш полигонов: regionName -> список точек (x,z) для создания WG-региона при claim
    private final Map<String, List<double[]>> polygonPoints = new ConcurrentHashMap<>();

    public ProvinceManager(EvropaStates plugin) {
        this.plugin = plugin;
    }

    // =================== ЗАГРУЗКА ===================

    public void loadAll() {
        provinces.clear();
        regionToProvince.clear();
        try (Connection conn = plugin.getDatabase().getConnection();
             ResultSet rs = conn.createStatement().executeQuery("SELECT * FROM provinces")) {
            while (rs.next()) {
                Province p = new Province(
                    rs.getString("id"),
                    rs.getString("name"),
                    rs.getString("world_name"),
                    rs.getString("region_name"),
                    Province.Type.valueOf(rs.getString("type")),
                    rs.getDouble("center_x"),
                    rs.getDouble("center_z"),
                    rs.getLong("created_at")
                );
                String mayorStr = rs.getString("mayor_uuid");
                if (mayorStr != null) p.setMayorId(UUID.fromString(mayorStr));
                p.setStateId(rs.getString("state_id"));
                p.setTreasury(rs.getLong("treasury"));
                p.setTaxDue(rs.getLong("tax_due"));
                provinces.put(p.getId(), p);
                regionToProvince.put(p.getRegionName(), p.getId());
            }
        } catch (SQLException e) {
            plugin.getLogger().log(Level.SEVERE, "Failed to load provinces", e);
        }

        // Синхронизация с BMMarker EVMC.json → провинции в БД.
        // Нейтральные провинции остаются только в BMMarker/BlueMap Marker Manager.
        plugin.getServer().getGlobalRegionScheduler().runDelayed(plugin, task -> {
            syncFromBMMarker();
            batchCreateOwnedWgRegions();
        }, 40L);
    }

    /**
     * Читает EVMC.json из BMMarker, для каждого SHAPE-маркера:
     * 1. Создаёт WG-полигональный регион (если не существует)
     * 2. Регистрирует провинцию (если не существует)
     */
    public void syncFromBMMarker() {
        String worldName = plugin.getConfig().getString("province-world", "world");

        plugin.getLogger().info("[Sync] Начало синхронизации. Мир: " + worldName);
        plugin.getLogger().info("[Sync] Загруженные миры: " + plugin.getServer().getWorlds().stream()
            .map(w -> w.getName()).collect(java.util.stream.Collectors.joining(", ")));

        // Путь к файлу BMMarker
        File bmMarkerDataFolder = null;
        var bmPlugin = plugin.getServer().getPluginManager().getPlugin("BMMarker");
        if (bmPlugin != null) {
            bmMarkerDataFolder = bmPlugin.getDataFolder();
            plugin.getLogger().info("[Sync] BMMarker DataFolder: " + bmMarkerDataFolder.getAbsolutePath());
        } else {
            bmMarkerDataFolder = new File(plugin.getDataFolder().getParentFile(), "BMMarker");
            plugin.getLogger().warning("[Sync] BMMarker плагин не найден, используем фоллбэк путь");
        }

        File evmcFile = new File(bmMarkerDataFolder, "data/" + worldName + "/EVMC.json");
        plugin.getLogger().info("[Sync] Путь к EVMC.json: " + evmcFile.getAbsolutePath());
        plugin.getLogger().info("[Sync] Файл существует: " + evmcFile.exists());

        if (!evmcFile.exists()) {
            plugin.getLogger().warning("[Sync] EVMC.json не найден!");
            return;
        }

        JsonObject root;
        try (Reader r = new InputStreamReader(new FileInputStream(evmcFile), StandardCharsets.UTF_8)) {
            root = JsonParser.parseReader(r).getAsJsonObject();
        } catch (Exception e) {
            plugin.getLogger().log(Level.SEVERE, "Ошибка чтения EVMC.json", e);
            return;
        }

        plugin.getLogger().info("[Sync] Маркеров в файле: " + root.size());

        // Маркеры лежат в root["markers"], а не в корне
        if (!root.has("markers")) {
            plugin.getLogger().warning("[Sync] Поле 'markers' не найдено в EVMC.json!");
            return;
        }
        JsonObject markersObj = root.getAsJsonObject("markers");
        plugin.getLogger().info("[Sync] Маркеров внутри 'markers': " + markersObj.size());

        int added = 0;
        int skipped = 0;
        for (Map.Entry<String, JsonElement> entry : markersObj.entrySet()) {
            String markerId = entry.getKey();
            JsonObject marker = entry.getValue().getAsJsonObject();

            JsonObject attrs = marker.getAsJsonObject("attributes");
            if (attrs == null) { skipped++; continue; }

            String regionName = "province_" + markerId;
            String label = attrs.has("LABEL")
                ? attrs.getAsJsonObject("LABEL").get("value").getAsString() : markerId;

            String markerType = marker.has("type") ? marker.get("type").getAsString() : "";

            // ── ELLIPSE маркер (спавн и т.п.) ─────────────────────────────
            if ("ELLIPSE".equals(markerType) && attrs.has("POSITION")
                && attrs.has("X_RADIUS") && attrs.has("Z_RADIUS")) {

                String posStr = attrs.getAsJsonObject("POSITION").get("value").getAsString();
                String[] posParts = posStr.split(",");
                double cx = Double.parseDouble(posParts[0].trim());
                double cz = Double.parseDouble(posParts[2].trim());
                double xr = attrs.getAsJsonObject("X_RADIUS").get("value").getAsDouble();
                double zr = attrs.getAsJsonObject("Z_RADIUS").get("value").getAsDouble();

                // Сохраняем bounding box эллипса для WG-региона
                List<double[]> ellipsePoints = List.of(
                    new double[]{cx - xr, cz - zr},
                    new double[]{cx + xr, cz - zr},
                    new double[]{cx + xr, cz + zr},
                    new double[]{cx - xr, cz + zr}
                );
                polygonPoints.put(regionName, ellipsePoints);

                // НЕ создаём WG-регион — только при claim!

                if (!regionToProvince.containsKey(regionName)) {
                    Province.Type type = label.equalsIgnoreCase("Spawn")
                        ? Province.Type.SPAWN : Province.Type.NEUTRAL;
                    Province p = new Province(UUID.randomUUID().toString(), label,
                        worldName, regionName, type, cx, cz, System.currentTimeMillis());
                    provinces.put(p.getId(), p);
                    regionToProvince.put(regionName, p.getId());
                    saveProvince(p);
                    added++;
                }
                continue;
            }

            // ── SHAPE маркер (полигон) ─────────────────────────────────────
            if (!"SHAPE".equals(markerType)) { skipped++; continue; }

            if (!attrs.has("ADD_EDGE")) {
                plugin.getLogger().warning("[Sync] Маркер " + markerId + " не имеет ADD_EDGE, пропускаем");
                skipped++;
                continue;
            }

            JsonArray edges = attrs.getAsJsonObject("ADD_EDGE").getAsJsonArray("value");
            List<double[]> points = new ArrayList<>();
            double sumX = 0, sumZ = 0;
            for (JsonElement edge : edges) {
                String[] parts = edge.getAsString().split(",");
                if (parts.length < 2) continue;
                double x = Double.parseDouble(parts[0].trim());
                double z = Double.parseDouble(parts[1].trim());
                points.add(new double[]{x, z});
                sumX += x;
                sumZ += z;
            }
            if (points.size() < 3) {
                plugin.getLogger().warning("[Sync] Маркер " + markerId + " имеет < 3 точек (" + points.size() + "), пропускаем");
                skipped++;
                continue;
            }

            double cx = sumX / points.size();
            double cz = sumZ / points.size();

            // Сохраняем полигон для создания WG-региона при claim
            polygonPoints.put(regionName, points);

            if (!regionToProvince.containsKey(regionName)) {
                Province p = new Province(
                    UUID.randomUUID().toString(),
                    label,
                    worldName,
                    regionName,
                    Province.Type.NEUTRAL,
                    cx, cz,
                    System.currentTimeMillis()
                );
                provinces.put(p.getId(), p);
                regionToProvince.put(regionName, p.getId());
                saveProvince(p);
                added++;
            }
        }

        plugin.getLogger().info("[Sync] Готово. Добавлено: " + added + ", пропущено: " + skipped + ", всего провинций: " + provinces.size());
    }

    /** Создаёт недостающие WG-регионы только для уже занятых провинций после рестарта. */
    private void batchCreateOwnedWgRegions() {
        String worldName = plugin.getConfig().getString("province-world", "world");
        List<Map.Entry<String, List<double[]>>> toCreate = new ArrayList<>();
        for (var entry : polygonPoints.entrySet()) {
            Province province = getProvinceByRegion(entry.getKey());
            if (province != null && province.isOwned()
                && !plugin.getWorldGuard().regionExists(entry.getKey(), worldName)) {
                toCreate.add(entry);
            }
        }
        if (toCreate.isEmpty()) {
            plugin.getLogger().info("[WG] Нет занятых провинций без WorldGuard-региона.");
            return;
        }
        plugin.getLogger().info("[WG] Создание " + toCreate.size() + " занятых регионов пачками по 20...");
        int batchSize = 20;
        for (int i = 0; i < toCreate.size(); i += batchSize) {
            int start = i;
            int end = Math.min(i + batchSize, toCreate.size());
            long delay = (i / batchSize) * 10L + 5L; // 10 тиков между пачками
            plugin.getServer().getGlobalRegionScheduler().runDelayed(plugin, t -> {
                for (int j = start; j < end; j++) {
                    var entry = toCreate.get(j);
                    plugin.getWorldGuard().createPolygonRegion(entry.getKey(), entry.getValue(), worldName);
                }
                plugin.getLogger().info("[WG] Создано " + end + "/" + toCreate.size() + " регионов.");
            }, delay);
        }
    }

    // =================== CLAIMING ===================

    public boolean claimProvince(Province province, State state, UUID mayorId) {
        if (province.getType() != Province.Type.NEUTRAL) return false;
        province.setType(Province.Type.STATE);
        province.setStateId(state.getId());
        province.setMayorId(mayorId);
        saveProvince(province);
        // Создаём WG-регион если ещё не существует
        if (!plugin.getWorldGuard().regionExists(province.getRegionName(), province.getWorldName())) {
            List<double[]> points = polygonPoints.get(province.getRegionName());
            if (points != null && points.size() >= 3) {
                plugin.getWorldGuard().createPolygonRegion(
                    province.getRegionName(), points, province.getWorldName());
            }
        }
        plugin.getWorldGuard().updateProvinceRegion(province, state);
        plugin.getBlueMap().updateProvince(province, state);
        plugin.getEvmc().updateProvinceDetail(province, state);
        plugin.getDatabase().log(state.getLeader().toString(), "CLAIM_PROVINCE", province.getId(), state.getId());
        return true;
    }

    public void releaseProvince(Province province) {
        if (province.getType() == Province.Type.SEA) {
            plugin.getSeaTerritoryManager().deleteTerritoryByRegion(province.getRegionName());
            return;
        }
        String stateId = province.getStateId();
        province.setType(Province.Type.NEUTRAL);
        province.setStateId(null);
        province.setMayorId(null);
        province.setTreasury(0);
        String originalNumber = province.getRegionName().replace("province_", "");
        province.setName(originalNumber);
        saveProvince(province);
        // Сбрасываем WG-регион (убираем членов, но оставляем регион)
        plugin.getWorldGuard().resetProvinceRegion(province);
        plugin.getBlueMap().removeProvince(province);
        plugin.getEvmc().resetProvinceToNeutral(province);
        plugin.getDatabase().log(null, "RELEASE_PROVINCE", province.getId(), stateId);
    }

    public void releaseAllProvincesOf(String stateId) {
        getProvincesOf(stateId).forEach(this::releaseProvince);
    }

    public Province registerSeaProvince(SeaTerritory territory, State state) {
        Province existing = getProvinceByRegion(territory.getRegionName());
        if (existing != null) {
            existing.setType(Province.Type.SEA);
            existing.setStateId(territory.getStateId());
            existing.setMayorId(null);
            saveProvince(existing);
            polygonPoints.put(territory.getRegionName(), buildCirclePoints(
                territory.getCenterX(), territory.getCenterZ(), territory.getRadius(), 15));
            return existing;
        }

        Province province = new Province(
            UUID.randomUUID().toString(),
            "Морская провинция",
            territory.getWorldName(),
            territory.getRegionName(),
            Province.Type.SEA,
            territory.getCenterX(),
            territory.getCenterZ(),
            territory.getCreatedAt()
        );
        province.setStateId(state != null ? state.getId() : territory.getStateId());
        province.setMayorId(null);
        provinces.put(province.getId(), province);
        regionToProvince.put(province.getRegionName(), province.getId());
        polygonPoints.put(province.getRegionName(), buildCirclePoints(
            territory.getCenterX(), territory.getCenterZ(), territory.getRadius(), 15));
        saveProvince(province);
        return province;
    }

    public void deleteSeaProvince(String regionName) {
        Province province = getProvinceByRegion(regionName);
        if (province == null) return;
        provinces.remove(province.getId());
        regionToProvince.remove(regionName);
        polygonPoints.remove(regionName);
        try (Connection conn = plugin.getDatabase().getConnection();
             PreparedStatement ps = conn.prepareStatement("DELETE FROM provinces WHERE id=?")) {
            ps.setString(1, province.getId());
            ps.executeUpdate();
        } catch (SQLException e) {
            plugin.getLogger().log(Level.SEVERE, "Failed to delete sea province", e);
        }
    }

    public void setMayor(Province province, UUID mayor) {
        if (province.getType() == Province.Type.SEA) return;
        province.setMayorId(mayor);
        saveProvince(province);
    }

    public boolean transferCapital(State state, Province newCapital) {
        long cooldown = plugin.getConfig().getLong("capital-transfer-cooldown", 36) * 3600_000L;
        if (System.currentTimeMillis() - state.getLastCapitalTransfer() < cooldown) return false;
        if (!newCapital.getStateId().equals(state.getId())) return false;
        state.setCapitalProvinceId(newCapital.getId());
        state.setLastCapitalTransfer(System.currentTimeMillis());
        newCapital.setMayorId(state.getLeader());
        saveProvince(newCapital);
        plugin.getStateManager().saveState(state);
        return true;
    }

    // =================== QUERY ===================

    public Province getProvince(String id) { return provinces.get(id); }

    public Province getProvinceByRegion(String regionName) {
        String id = regionToProvince.get(regionName);
        return id != null ? provinces.get(id) : null;
    }

    public Province getProvinceByName(String name) {
        return provinces.values().stream()
            .filter(p -> p.getName().equalsIgnoreCase(name))
            .findFirst().orElse(null);
    }

    /**
     * Проверяет, занято ли название провинции другой провинцией.
     * @param name  проверяемое имя
     * @param excludeId  ID провинции, которую исключить из проверки (null = не исключать)
     */
    public boolean isProvinceNameTaken(String name, String excludeId) {
        return provinces.values().stream()
            .filter(p -> excludeId == null || !p.getId().equals(excludeId))
            .anyMatch(p -> p.getName().equalsIgnoreCase(name));
    }

    public Province getProvinceAt(Location loc) {
        // Сначала проверяем WG (быстро, но только для занятых провинций)
        String regionName = plugin.getWorldGuard().getRegionAt(loc);
        if (regionName != null) {
            Province p = getProvinceByRegion(regionName);
            if (p != null) return p;
        }
        // Фоллбэк: проверяем полигоны для нейтральных провинций
        double px = loc.getX(), pz = loc.getZ();
        for (Map.Entry<String, List<double[]>> entry : polygonPoints.entrySet()) {
            if (pointInPolygon(px, pz, entry.getValue())) {
                return getProvinceByRegion(entry.getKey());
            }
        }
        return null;
    }

    /** Ray-casting алгоритм для проверки точки внутри полигона */
    private boolean pointInPolygon(double px, double pz, List<double[]> polygon) {
        boolean inside = false;
        int n = polygon.size();
        for (int i = 0, j = n - 1; i < n; j = i++) {
            double xi = polygon.get(i)[0], zi = polygon.get(i)[1];
            double xj = polygon.get(j)[0], zj = polygon.get(j)[1];
            if ((zi > pz) != (zj > pz) &&
                px < (xj - xi) * (pz - zi) / (zj - zi) + xi) {
                inside = !inside;
            }
        }
        return inside;
    }

    private boolean segmentsIntersect(double[] a, double[] b, double[] c, double[] d) {
        double d1 = direction(c, d, a);
        double d2 = direction(c, d, b);
        double d3 = direction(a, b, c);
        double d4 = direction(a, b, d);
        if (((d1 > 0 && d2 < 0) || (d1 < 0 && d2 > 0))
            && ((d3 > 0 && d4 < 0) || (d3 < 0 && d4 > 0))) {
            return true;
        }
        return d1 == 0 && onSegment(c, d, a)
            || d2 == 0 && onSegment(c, d, b)
            || d3 == 0 && onSegment(a, b, c)
            || d4 == 0 && onSegment(a, b, d);
    }

    private double direction(double[] a, double[] b, double[] c) {
        return (c[0] - a[0]) * (b[1] - a[1]) - (b[0] - a[0]) * (c[1] - a[1]);
    }

    private boolean onSegment(double[] a, double[] b, double[] c) {
        return Math.min(a[0], b[0]) <= c[0] && c[0] <= Math.max(a[0], b[0])
            && Math.min(a[1], b[1]) <= c[1] && c[1] <= Math.max(a[1], b[1]);
    }

    private double segmentDistanceSquared(double[] a, double[] b, double[] c, double[] d) {
        return Math.min(
            Math.min(distanceSquaredToSegment(a, c, d), distanceSquaredToSegment(b, c, d)),
            Math.min(distanceSquaredToSegment(c, a, b), distanceSquaredToSegment(d, a, b))
        );
    }

    private double distanceSquaredToSegment(double[] p, double[] a, double[] b) {
        double dx = b[0] - a[0];
        double dz = b[1] - a[1];
        double lengthSquared = dx * dx + dz * dz;
        if (lengthSquared == 0) {
            double x = p[0] - a[0];
            double z = p[1] - a[1];
            return x * x + z * z;
        }
        double t = ((p[0] - a[0]) * dx + (p[1] - a[1]) * dz) / lengthSquared;
        t = Math.max(0, Math.min(1, t));
        double closestX = a[0] + t * dx;
        double closestZ = a[1] + t * dz;
        double x = p[0] - closestX;
        double z = p[1] - closestZ;
        return x * x + z * z;
    }

    public List<Province> getProvincesOf(String stateId) {
        return provinces.values().stream()
            .filter(p -> stateId.equals(p.getStateId()))
            .collect(Collectors.toList());
    }

    public int getProvinceCountOf(String stateId) {
        return (int) provinces.values().stream()
            .filter(p -> stateId.equals(p.getStateId())).count();
    }

    public boolean isColony(Province province) {
        if (province == null || province.getStateId() == null || province.getType() == Province.Type.SEA) {
            return false;
        }
        State state = plugin.getStateManager().getState(province.getStateId());
        if (state == null || state.getCapitalProvinceId() == null) return false;
        if (province.getId().equals(state.getCapitalProvinceId())) return false;
        return !getLandConnectedProvinceIds(state).contains(province.getId());
    }

    public Set<String> getLandConnectedProvinceIds(State state) {
        if (state == null || state.getCapitalProvinceId() == null) return Collections.emptySet();
        Map<String, Province> land = getProvincesOf(state.getId()).stream()
            .filter(this::isLandProvinceForColonyGraph)
            .collect(Collectors.toMap(Province::getId, p -> p, (a, b) -> a, LinkedHashMap::new));
        Province capital = land.get(state.getCapitalProvinceId());
        if (capital == null) return Collections.emptySet();

        Set<String> connected = new LinkedHashSet<>();
        ArrayDeque<Province> queue = new ArrayDeque<>();
        connected.add(capital.getId());
        queue.add(capital);

        while (!queue.isEmpty()) {
            Province current = queue.removeFirst();
            for (Province candidate : land.values()) {
                if (connected.contains(candidate.getId())) continue;
                if (areLandConnected(current, candidate)) {
                    connected.add(candidate.getId());
                    queue.add(candidate);
                }
            }
        }
        return connected;
    }

    private boolean isLandProvinceForColonyGraph(Province province) {
        return province.getStateId() != null && province.getType() != Province.Type.SEA;
    }

    private boolean areLandConnected(Province first, Province second) {
        List<double[]> firstPoints = polygonPoints.get(first.getRegionName());
        List<double[]> secondPoints = polygonPoints.get(second.getRegionName());
        if (firstPoints == null || secondPoints == null || firstPoints.size() < 3 || secondPoints.size() < 3) {
            return false;
        }
        for (double[] point : firstPoints) {
            if (pointInPolygon(point[0], point[1], secondPoints)) return true;
        }
        for (double[] point : secondPoints) {
            if (pointInPolygon(point[0], point[1], firstPoints)) return true;
        }

        double maxDistance = plugin.getConfig().getDouble("colonies.land-connection-distance", 2.0D);
        double maxSquared = maxDistance * maxDistance;
        for (int i = 0, j = firstPoints.size() - 1; i < firstPoints.size(); j = i++) {
            double[] a = firstPoints.get(j);
            double[] b = firstPoints.get(i);
            for (int k = 0, l = secondPoints.size() - 1; k < secondPoints.size(); l = k++) {
                double[] c = secondPoints.get(l);
                double[] d = secondPoints.get(k);
                if (segmentsIntersect(a, b, c, d)
                    || segmentDistanceSquared(a, b, c, d) <= maxSquared) {
                    return true;
                }
            }
        }
        return false;
    }

    public long getTotalTreasuryOf(String stateId) {
        return provinces.values().stream()
            .filter(p -> stateId.equals(p.getStateId()))
            .mapToLong(Province::getTreasury).sum();
    }

    public Collection<Province> getAllProvinces() { return provinces.values(); }

    public Optional<List<double[]>> getPolygonPoints(String regionName) {
        return Optional.ofNullable(polygonPoints.get(regionName));
    }

    // =================== PERSISTENCE ===================

    public void saveProvince(Province p) {
        try (Connection conn = plugin.getDatabase().getConnection();
             PreparedStatement ps = conn.prepareStatement(
                 "INSERT OR REPLACE INTO provinces(id,name,world_name,region_name,type,state_id," +
                 "mayor_uuid,treasury,center_x,center_z,created_at,tax_due) VALUES(?,?,?,?,?,?,?,?,?,?,?,?)")) {
            ps.setString(1, p.getId());
            ps.setString(2, p.getName());
            ps.setString(3, p.getWorldName());
            ps.setString(4, p.getRegionName());
            ps.setString(5, p.getType().name());
            ps.setString(6, p.getStateId());
            ps.setString(7, p.getMayorId() != null ? p.getMayorId().toString() : null);
            ps.setLong(8, p.getTreasury());
            ps.setDouble(9, p.getCenterX());
            ps.setDouble(10, p.getCenterZ());
            ps.setLong(11, p.getCreatedAt());
            ps.setLong(12, p.getTaxDue());
            ps.executeUpdate();
        } catch (SQLException e) {
            plugin.getLogger().log(Level.SEVERE, "Failed to save province", e);
        }
    }

    public void deleteProvince(Province province) {
        if (province.isOwned()) releaseProvince(province);
        provinces.remove(province.getId());
        regionToProvince.remove(province.getRegionName());
        try (Connection conn = plugin.getDatabase().getConnection();
             PreparedStatement ps = conn.prepareStatement("DELETE FROM provinces WHERE id=?")) {
            ps.setString(1, province.getId());
            ps.executeUpdate();
        } catch (SQLException e) {
            plugin.getLogger().log(Level.SEVERE, "Failed to delete province", e);
        }
        plugin.getBlueMap().removeProvince(province);
    }

    public boolean isPlayerInProvince(Player player, Province province) {
        return plugin.getWorldGuard().isInRegion(player.getLocation(), province.getRegionName());
    }

    // Оставляем для совместимости
    public Province registerProvince(String regionName, String name, String worldName,
                                     Province.Type type, double cx, double cz) {
        String id = UUID.randomUUID().toString();
        Province p = new Province(id, name, worldName, regionName, type, cx, cz, System.currentTimeMillis());
        provinces.put(id, p);
        regionToProvince.put(regionName, id);
        saveProvince(p);
        return p;
    }

    private List<double[]> buildCirclePoints(double centerX, double centerZ, int radius, int points) {
        List<double[]> result = new ArrayList<>();
        for (int i = 0; i < points; i++) {
            double angle = (Math.PI * 2.0D * i) / points;
            result.add(new double[]{
                centerX + Math.cos(angle) * radius,
                centerZ + Math.sin(angle) * radius
            });
        }
        return result;
    }
}
