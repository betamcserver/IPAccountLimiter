package com.johnymuffin.beta.ipaccountlimiter;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;

import java.io.File;
import java.io.FileReader;
import java.io.FileWriter;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public class IPAccountStorage {
    private JsonObject jsonData;
    private File storageFile;
    private int accountTimeout;
    private IPAccountLimiter plugin;

    public IPAccountStorage(IPAccountLimiter plugin) {
        this.plugin = plugin;
        storageFile = new File(plugin.getDataFolder(), "storage.json");

        accountTimeout = plugin.getIpAccountConfig().getConfigInteger("forget-ip-after");

        if (!storageFile.exists()) {
            storageFile.getParentFile().mkdirs();
            try (FileWriter file = new FileWriter(storageFile)) {
                plugin.logInfo("Generating new storage.json file");
                jsonData = new JsonObject();
                file.write(jsonData.toString());
                file.flush();
            } catch (IOException e) {
                e.printStackTrace();
            }
        }

        try {
            plugin.logInfo("Reading storage.json file");
            jsonData = (JsonObject) JsonParser.parseReader(new FileReader(storageFile));
        } catch (JsonParseException e) {
            plugin.logInfo("storage.json file is corrupt: " + e + ": " + e.getMessage());
            jsonData = new JsonObject();
            saveData();
        } catch (Exception e) {
            System.out.println("Error reading storage.json, changing to memory only cache: " + e + ": " + e.getMessage());
            jsonData = new JsonObject();
        }


    }

    private JsonArray getIPArray(String ip) {
        if (jsonData.has(ip)) {
            return jsonData.get(ip).getAsJsonArray();
        }
        return new JsonArray();
    }


    public int otherAccounts(UUID uuid, String ip) {
        int count = 0;
        JsonArray ipArray = getIPArray(ip);
        for (int i = 0; i < ipArray.size(); i++) {
            JsonObject userObject = ipArray.get(i).getAsJsonObject();
            if (userObject.has("unix") && userObject.get("unix").getAsLong() > ((System.currentTimeMillis() / 1000L) - accountTimeout)) {
                if (!(userObject.has("uuid") && userObject.get("uuid").getAsString().equals(uuid.toString()))) {
                    count = count + 1;
                }

            }
        }
        return count;
    }


    public void updateUserDetails(UUID uuid, String ip) {
        if (!jsonData.has(ip)) {
            addUserEntry(uuid, ip);
        }
        JsonArray ipArray = getIPArray(ip);
        for (int i = 0; i < ipArray.size(); i++) {
            JsonObject userObject = ipArray.get(i).getAsJsonObject();
            if (userObject.has("uuid") && userObject.get("uuid").getAsString().equals(uuid.toString())) {
                userObject.addProperty("unix", (System.currentTimeMillis() / 1000L));
                ipArray.remove(i);
                ipArray.add(userObject);
                jsonData.add(ip, ipArray);
                return;
            }
        }
        addUserEntry(uuid, ip);
    }

    public boolean deleteIPRecords(String ip) {
        if (!jsonData.has(ip)) {
            return false;
        }
        jsonData.remove(ip);
        return true;

    }


    private void addUserEntry(UUID uuid, String ip) {
        JsonArray ipArray = getIPArray(ip);
        JsonObject userObject = new JsonObject();
        userObject.addProperty("uuid", uuid.toString());
        userObject.addProperty("unix", (System.currentTimeMillis() / 1000L));
        ipArray.add(userObject);
        jsonData.add(ip, ipArray);
    }


    /**
     * Builds an index of all stored entries by UUID string. The index is only
     * valid until the stored data is modified by something other than
     * {@link #rekeyEntries(Map, UUID, UUID)}.
     */
    public Map<String, List<JsonObject>> buildUuidIndex() {
        Map<String, List<JsonObject>> index = new HashMap<>();
        for (Map.Entry<String, JsonElement> ipEntry : jsonData.entrySet()) {
            if (!ipEntry.getValue().isJsonArray()) continue;
            for (JsonElement element : ipEntry.getValue().getAsJsonArray()) {
                if (!element.isJsonObject()) continue;
                JsonObject userObject = element.getAsJsonObject();
                if (userObject.has("uuid")) {
                    index.computeIfAbsent(userObject.get("uuid").getAsString(), k -> new ArrayList<>()).add(userObject);
                }
            }
        }
        return index;
    }

    /**
     * Replaces {@code oldId} with {@code newId} in all entries of the index,
     * without saving. The caller must make sure that no entries exist for
     * {@code newId}.
     */
    public void rekeyEntries(Map<String, List<JsonObject>> index, UUID oldId, UUID newId) {
        List<JsonObject> entries = index.remove(oldId.toString());
        if (entries == null) return;
        for (JsonObject userObject : entries) {
            userObject.addProperty("uuid", newId.toString());
        }
        index.put(newId.toString(), entries);
    }

    public void saveData() {
        saveJsonArray();
    }


    private void saveJsonArray() {
        try (FileWriter file = new FileWriter(storageFile)) {
            System.out.println("Saving storage.json for IP Account Limiter");
            file.write(jsonData.toString());
            file.flush();
        } catch (IOException e) {
            e.printStackTrace();
        }
    }

}
