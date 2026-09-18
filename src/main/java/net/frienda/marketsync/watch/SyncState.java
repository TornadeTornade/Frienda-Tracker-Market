package net.frienda.marketsync.watch;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.fabricmc.loader.api.FabricLoader;
import net.frienda.marketsync.FriendaTrackerMarket;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * config/frienda-tracker-market/state.json — ne retient que la date de la dernière vente déjà
 * envoyée à Supabase, pour ne jamais renvoyer deux fois le même historique après un redémarrage.
 * (Les annonces actives n'ont pas besoin d'un tel état : elles sont envoyées via upsert, donc
 * les renvoyer après un redémarrage est sans risque.)
 */
public class SyncState {
    private static final Path STATE_FILE = FabricLoader.getInstance().getConfigDir()
            .resolve("frienda-tracker-market").resolve("state.json");

    private long lastSyncedSaleTimestamp = 0L;

    public static SyncState load() {
        SyncState state = new SyncState();
        try {
            if (Files.exists(STATE_FILE)) {
                JsonObject root = JsonParser.parseString(Files.readString(STATE_FILE, StandardCharsets.UTF_8)).getAsJsonObject();
                if (root.has("lastSyncedSaleTimestamp")) {
                    state.lastSyncedSaleTimestamp = root.get("lastSyncedSaleTimestamp").getAsLong();
                }
            }
        } catch (Exception e) {
            FriendaTrackerMarket.LOGGER.warn("[MarketSync] Impossible de lire state.json, on repart de zéro (backfill complet) : {}", e.toString());
        }
        return state;
    }

    public void save() {
        try {
            Files.createDirectories(STATE_FILE.getParent());
            JsonObject root = new JsonObject();
            root.addProperty("lastSyncedSaleTimestamp", lastSyncedSaleTimestamp);
            Files.writeString(STATE_FILE, root.toString(), StandardCharsets.UTF_8);
        } catch (Exception e) {
            FriendaTrackerMarket.LOGGER.warn("[MarketSync] Impossible d'écrire state.json : {}", e.toString());
        }
    }

    public long getLastSyncedSaleTimestamp() { return lastSyncedSaleTimestamp; }
    public void setLastSyncedSaleTimestamp(long ts) { this.lastSyncedSaleTimestamp = ts; }
}
