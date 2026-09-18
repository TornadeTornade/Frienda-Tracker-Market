package net.frienda.marketsync.config;

import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.fabricmc.loader.api.FabricLoader;
import net.frienda.marketsync.FriendaTrackerMarket;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * config/frienda-tracker-market/config.json — créé automatiquement avec des valeurs par défaut
 * sensées au premier lancement si absent.
 */
public class SyncConfig {
    private static final Path CONFIG_FILE = FabricLoader.getInstance().getConfigDir()
            .resolve("frienda-tracker-market").resolve("config.json");

    private static String supabaseUrl = "";
    private static String supabaseServiceRoleKey = "";
    private static boolean enabled = false;

    private static String marketDataPath = "config/marketplace/data.json";

    private static String watchMode = "instant"; // "instant" (WatchService) ou "polling"
    private static int pollingIntervalSeconds = 15;
    private static int debounceMs = 500;

    private static boolean logSuccessfulSync = true;

    private static String listingsTable = "market_listings";
    private static String transactionsTable = "market_transactions";

    public static void load() {
        try {
            if (!Files.exists(CONFIG_FILE)) {
                Files.createDirectories(CONFIG_FILE.getParent());
                writeDefaults();
                FriendaTrackerMarket.LOGGER.warn("[MarketSync] config/frienda-tracker-market/config.json créé — renseigne supabaseUrl/supabaseServiceRoleKey et passe enabled à true.");
                return;
            }

            JsonObject root = JsonParser.parseString(Files.readString(CONFIG_FILE, StandardCharsets.UTF_8)).getAsJsonObject();

            supabaseUrl = getString(root, "supabaseUrl", supabaseUrl);
            supabaseServiceRoleKey = getString(root, "supabaseServiceRoleKey", supabaseServiceRoleKey);
            enabled = root.has("enabled") && root.get("enabled").getAsBoolean();

            marketDataPath = getString(root, "marketDataPath", marketDataPath);
            watchMode = getString(root, "watchMode", watchMode);
            pollingIntervalSeconds = root.has("pollingIntervalSeconds") ? root.get("pollingIntervalSeconds").getAsInt() : pollingIntervalSeconds;
            debounceMs = root.has("debounceMs") ? root.get("debounceMs").getAsInt() : debounceMs;

            logSuccessfulSync = !root.has("logSuccessfulSync") || root.get("logSuccessfulSync").getAsBoolean();

            listingsTable = getString(root, "listingsTable", listingsTable);
            transactionsTable = getString(root, "transactionsTable", transactionsTable);

            if (enabled && (supabaseUrl.isBlank() || supabaseServiceRoleKey.isBlank() || supabaseUrl.contains("xxxxxxxxxxxx"))) {
                FriendaTrackerMarket.LOGGER.warn("[MarketSync] Synchronisation activée mais supabaseUrl/supabaseServiceRoleKey incomplets — désactivée.");
                enabled = false;
            }

            if (enabled) {
                FriendaTrackerMarket.LOGGER.info("[MarketSync] Synchronisation ACTIVÉE vers {} (mode {}, fichier surveillé : {})", supabaseUrl, watchMode, marketDataPath);
            } else {
                FriendaTrackerMarket.LOGGER.info("[MarketSync] Synchronisation désactivée (enabled=false dans config.json).");
            }
        } catch (Exception e) {
            FriendaTrackerMarket.LOGGER.error("[MarketSync] Impossible de lire config/frienda-tracker-market/config.json", e);
            enabled = false;
        }
    }

    private static void writeDefaults() throws Exception {
        JsonObject root = new JsonObject();
        root.addProperty("supabaseUrl", "https://xxxxxxxxxxxx.supabase.co");
        root.addProperty("supabaseServiceRoleKey", "");
        root.addProperty("enabled", false);
        root.addProperty("marketDataPath", marketDataPath);
        root.addProperty("watchMode", watchMode);
        root.addProperty("pollingIntervalSeconds", pollingIntervalSeconds);
        root.addProperty("debounceMs", debounceMs);
        root.addProperty("logSuccessfulSync", logSuccessfulSync);
        root.addProperty("listingsTable", listingsTable);
        root.addProperty("transactionsTable", transactionsTable);
        Files.writeString(CONFIG_FILE, new GsonBuilder().setPrettyPrinting().create().toJson(root), StandardCharsets.UTF_8);
    }

    private static String getString(JsonObject root, String key, String fallback) {
        return root.has(key) ? root.get(key).getAsString() : fallback;
    }

    public static boolean isEnabled() { return enabled; }
    public static String getSupabaseUrl() { return supabaseUrl; }
    public static String getSupabaseServiceRoleKey() { return supabaseServiceRoleKey; }
    public static Path getMarketDataPath() { return Path.of(marketDataPath); }
    public static boolean isPollingMode() { return "polling".equalsIgnoreCase(watchMode); }
    public static int getPollingIntervalSeconds() { return pollingIntervalSeconds; }
    public static int getDebounceMs() { return debounceMs; }
    public static boolean isLogSuccessfulSync() { return logSuccessfulSync; }
    public static String getListingsTable() { return listingsTable; }
    public static String getTransactionsTable() { return transactionsTable; }
}
