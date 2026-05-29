package me.evropa.states.managers;

import me.evropa.states.EvropaStates;
import me.evropa.states.models.Province;
import me.evropa.states.models.SpawnRental;
import me.evropa.states.models.State;
import org.bukkit.Bukkit;
import org.bukkit.scheduler.BukkitTask;

import java.time.*;
import java.time.format.DateTimeFormatter;
import java.util.concurrent.TimeUnit;

public class TaxManager {

    private final EvropaStates plugin;
    private io.papermc.paper.threadedregions.scheduler.ScheduledTask scheduledTask;

    public TaxManager(EvropaStates plugin) {
        this.plugin = plugin;
    }

    public void scheduleTaxCollection() {
        String dayStr = plugin.getConfig().getString("tax.day", "MON").toUpperCase();
        String timeStr = plugin.getConfig().getString("tax.time", "12:00");

        DayOfWeek targetDay = DayOfWeek.valueOf(dayStr.length() == 3
            ? expandDay(dayStr) : dayStr);
        LocalTime targetTime = LocalTime.parse(timeStr, DateTimeFormatter.ofPattern("H:mm"));

        long delayMillis = computeDelayMillis(targetDay, targetTime);
        long weekMillis = TimeUnit.DAYS.toMillis(7);

        // Folia: use global region scheduler for tax (not tied to any world/chunk)
        scheduledTask = plugin.getServer().getGlobalRegionScheduler().runAtFixedRate(
            plugin,
            task -> collectAllTaxes(),
            delayMillis / 50,       // convert ms to ticks (approx)
            weekMillis / 50
        );

        plugin.getLogger().info("Tax collection scheduled: every " + targetDay +
            " at " + timeStr + " (next in " + (delayMillis / 3600_000) + "h)");
    }

    private String expandDay(String abbr) {
        return switch (abbr) {
            case "MON" -> "MONDAY";
            case "TUE" -> "TUESDAY";
            case "WED" -> "WEDNESDAY";
            case "THU" -> "THURSDAY";
            case "FRI" -> "FRIDAY";
            case "SAT" -> "SATURDAY";
            case "SUN" -> "SUNDAY";
            default -> abbr;
        };
    }

    private long computeDelayMillis(DayOfWeek targetDay, LocalTime targetTime) {
        ZonedDateTime now = ZonedDateTime.now();
        ZonedDateTime next = now.with(java.time.temporal.TemporalAdjusters.nextOrSame(targetDay))
            .with(targetTime).withNano(0);
        if (!next.isAfter(now)) {
            next = next.plusWeeks(1);
        }
        return Duration.between(now, next).toMillis();
    }

    public void collectAllTaxes() {
        plugin.getLogger().info("Starting weekly tax collection...");

        // --- Provinces ---
        for (Province province : plugin.getProvinceManager().getAllProvinces()) {
            if (!province.isOwned()) continue;
            State state = plugin.getStateManager().getState(province.getStateId());
            if (state == null) continue;

            int tax = province.getWeeklyTax(plugin);
            boolean paid = deductProvinceTax(province, state, tax);

            if (!paid) {
                plugin.getLogger().info("Province " + province.getName() + " couldn't pay tax — releasing.");
                plugin.getProvinceManager().releaseProvince(province);
                notifyLeader(state, "§cПровинция §e" + province.getName() +
                    "§c не смогла оплатить налог и стала нейтральной.");
            } else {
                plugin.getProvinceManager().saveProvince(province);
            }
        }

        // --- Spawn rentals ---
        for (SpawnRental rental : plugin.getSpawnManager().getAllRentals()) {
            if (!rental.isOccupied()) continue;
            if (rental.hasFreeWeeks()) {
                rental.setFreeWeeks(rental.getFreeWeeks() - 1);
                plugin.getSpawnManager().saveRental(rental);
                continue;
            }
            if (!rental.takeTreasury(rental.getWeeklyPrice())) {
                // Evict
                plugin.getSpawnManager().evict(rental);
            } else {
                // Transfer rent to spawn treasury
                plugin.getSpawnManager().addToSpawnTreasury(rental.getWeeklyPrice());
                plugin.getSpawnManager().saveRental(rental);
            }
        }

        plugin.getBlueMap().refreshAll();
        plugin.getLogger().info("Tax collection complete.");
    }

    /**
     * Tries to pay tax from: province treasury → state treasury → other provinces
     */
    private boolean deductProvinceTax(Province province, State state, long tax) {
        // 1. Province treasury
        if (province.takeTreasury(tax)) return true;

        long remaining = tax - province.getTreasury();
        province.setTreasury(0);

        // 2. State global treasury (shared across all provinces of the state)
        //    We represent it as the sum of all non-capital province treasuries (first available)
        for (Province other : plugin.getProvinceManager().getProvincesOf(state.getId())) {
            if (other.getId().equals(province.getId())) continue;
            if (other.takeTreasury(remaining)) {
                plugin.getProvinceManager().saveProvince(other);
                return true;
            } else {
                remaining -= other.getTreasury();
                other.setTreasury(0);
                plugin.getProvinceManager().saveProvince(other);
                if (remaining <= 0) return true;
            }
        }
        return false;
    }

    private void notifyLeader(State state, String msg) {
        var leader = plugin.getServer().getPlayer(state.getLeader());
        if (leader != null) leader.sendMessage(msg);
    }

    public void cancelScheduled() {
        if (scheduledTask != null) scheduledTask.cancel();
    }
}
