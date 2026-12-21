package net.frienda.marketsync.supabase;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import net.frienda.marketsync.FriendaTrackerMarket;
import net.frienda.marketsync.config.SyncConfig;
import net.frienda.marketsync.model.ContentEntry;
import net.frienda.marketsync.model.ListingSnapshot;
import net.frienda.marketsync.model.SaleSnapshot;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.time.Instant;
import java.util.List;

/**
 * Pousse les instantanés lus dans data.json vers les tables Supabase (market_listings /
 * market_transactions, noms configurables). Toutes les requêtes sont asynchrones et un échec
 * n'affecte jamais le jeu — seule la lecture du fichier local compte comme source de vérité.
 */
public final class SupabaseClient {
    private static final SupabaseClient INSTANCE = new SupabaseClient();
    private final HttpClient http = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(5))
            .build();

    private SupabaseClient() {}

    public static SupabaseClient getInstance() { return INSTANCE; }

    /** Insère ou met à jour l'annonce (upsert sur listing_uid) — sans risque à rejouer après un redémarrage. */
    public void upsertListing(ListingSnapshot listing) {
        if (!SyncConfig.isEnabled()) return;

        JsonObject body = new JsonObject();
        body.addProperty("listing_uid", listing.syntheticId().toString());
        body.addProperty("seller_uuid", listing.sellerUuid().toString());
        body.addProperty("seller_name", listing.sellerName());
        body.addProperty("item_id", listing.itemId());
        body.addProperty("item_name", listing.itemName());
        body.addProperty("item_count", listing.itemCount());
        body.addProperty("price", listing.price());
        body.addProperty("currency", listing.currency());
        body.addProperty("status", "active");
        // Toujours envoyé (tableau vide pour un objet normal) : un upsert écrase l'ancienne valeur.
        body.add("item_contents", contentsToJson(listing.contents()));

        HttpRequest request = baseRequest(SyncConfig.getListingsTable() + "?on_conflict=listing_uid", "return=minimum,resolution=merge-duplicates")
                .POST(HttpRequest.BodyPublishers.ofString(body.toString()))
                .build();
        send(request, "upsertListing");
    }

    /** Passe une annonce à "sold" ou "cancelled" (PATCH par listing_uid). */
    public void closeListing(java.util.UUID listingUid, String status) {
        if (!SyncConfig.isEnabled()) return;

        JsonObject patch = new JsonObject();
        patch.addProperty("status", status);
        patch.addProperty("closed_at", Instant.now().toString());

        HttpRequest request = baseRequest(SyncConfig.getListingsTable() + "?listing_uid=eq." + listingUid, "return=minimum")
                .method("PATCH", HttpRequest.BodyPublishers.ofString(patch.toString()))
                .build();
        send(request, "closeListing(" + status + ")");
    }

    /** Insère une vente dans le log append-only. */
    public void insertTransaction(SaleSnapshot sale) {
        if (!SyncConfig.isEnabled()) return;

        JsonObject tx = new JsonObject();
        tx.addProperty("seller_uuid", sale.sellerUuid().toString());
        tx.addProperty("seller_name", sale.sellerName());
        tx.addProperty("buyer_uuid", sale.buyerUuid().toString());
        tx.addProperty("buyer_name", sale.buyerName());
        tx.addProperty("item_id", sale.itemId());
        tx.addProperty("item_name", sale.itemName());
        tx.addProperty("item_count", sale.itemCount());
        tx.addProperty("price", sale.price());
        tx.addProperty("currency", sale.currency());
        tx.addProperty("sold_at", Instant.ofEpochMilli(sale.timestamp()).toString());
        tx.add("item_contents", contentsToJson(sale.contents()));

        HttpRequest request = baseRequest(SyncConfig.getTransactionsTable(), "return=minimum")
                .POST(HttpRequest.BodyPublishers.ofString(tx.toString()))
                .build();
        send(request, "insertTransaction");
    }

    private static JsonArray contentsToJson(List<ContentEntry> contents) {
        JsonArray array = new JsonArray();
        if (contents != null) {
            for (ContentEntry entry : contents) {
                JsonObject o = new JsonObject();
                o.addProperty("item_id", entry.itemId());
                o.addProperty("item_name", entry.itemName());
                o.addProperty("count", entry.count());
                array.add(o);
            }
        }
        return array;
    }

    private HttpRequest.Builder baseRequest(String pathAndQuery, String preferHeader) {
        return HttpRequest.newBuilder()
                .uri(URI.create(stripTrailingSlash(SyncConfig.getSupabaseUrl()) + "/rest/v1/" + pathAndQuery))
                .timeout(Duration.ofSeconds(10))
                .header("apikey", SyncConfig.getSupabaseServiceRoleKey())
                .header("Authorization", "Bearer " + SyncConfig.getSupabaseServiceRoleKey())
                .header("Content-Type", "application/json")
                .header("Prefer", preferHeader);
    }

    private void send(HttpRequest request, String label) {
        http.sendAsync(request, HttpResponse.BodyHandlers.ofString())
                .whenComplete((response, error) -> {
                    if (error != null) {
                        FriendaTrackerMarket.LOGGER.warn("[MarketSync] Supabase {} a échoué (réseau) : {}", label, error.toString());
                    } else if (response.statusCode() >= 300) {
                        FriendaTrackerMarket.LOGGER.warn("[MarketSync] Supabase {} a répondu {} : {}", label, response.statusCode(), response.body());
                    } else if (SyncConfig.isLogSuccessfulSync()) {
                        FriendaTrackerMarket.LOGGER.info("[MarketSync] Supabase {} OK ({})", label, response.statusCode());
                    }
                });
    }

    private static String stripTrailingSlash(String url) {
        return url.endsWith("/") ? url.substring(0, url.length() - 1) : url;
    }
}
