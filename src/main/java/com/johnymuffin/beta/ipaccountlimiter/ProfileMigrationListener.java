package com.johnymuffin.beta.ipaccountlimiter;

import com.google.gson.JsonObject;
import com.legacyminecraft.poseidon.event.profile.PlayerProfileIdChangedEvent;
import org.bukkit.Bukkit;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;

import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Migrates stored IP records when a player's UUID changes. Changes are
 * batched and saved once on the next tick.
 */
public class ProfileMigrationListener implements Listener {

    private final IPAccountLimiter plugin;

    // Index of the stored entries by UUID, valid for the current batch only
    private Map<String, List<JsonObject>> index;
    private boolean flushScheduled;
    private int rekeyed;
    private int skipped;

    public ProfileMigrationListener(IPAccountLimiter plugin) {
        this.plugin = plugin;
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onProfileIdChanged(PlayerProfileIdChangedEvent event) {
        UUID oldId = event.getOldId();
        UUID newId = event.getNewId();
        if (oldId.equals(newId)) return;

        if (index == null) {
            index = plugin.getIpAccountStorage().buildUuidIndex();
            scheduleFlush();
        }
        if (!index.containsKey(oldId.toString())) return;

        if (index.containsKey(newId.toString())) {
            Bukkit.getLogger().warning("[" + plugin.getDescription().getName() + "] Not migrating IP records of "
                    + event.getProfile().getName() + " from " + oldId + " to " + newId
                    + ": IP records already exist for the new UUID");
            skipped++;
            return;
        }

        plugin.getIpAccountStorage().rekeyEntries(index, oldId, newId);
        rekeyed++;
    }

    private void scheduleFlush() {
        if (flushScheduled) return;
        flushScheduled = true;
        Bukkit.getScheduler().scheduleSyncDelayedTask(plugin, this::flush, 1L);
    }

    private void flush() {
        flushScheduled = false;
        index = null;
        if (rekeyed == 0 && skipped == 0) return;

        if (rekeyed > 0) {
            plugin.getIpAccountStorage().saveData();
        }
        plugin.logInfo("Profile migration: " + rekeyed + " re-keyed, " + skipped + " skipped");
        rekeyed = 0;
        skipped = 0;
    }
}
