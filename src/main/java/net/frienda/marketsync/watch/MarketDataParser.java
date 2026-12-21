package net.frienda.marketsync.watch;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.frienda.marketsync.model.ContentEntry;
import net.frienda.marketsync.model.ListingSnapshot;
import net.frienda.marketsync.model.SaleSnapshot;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.ContainerComponent;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NbtElement;
import net.minecraft.nbt.NbtHelper;
import net.minecraft.nbt.NbtOps;
import net.minecraft.registry.DynamicRegistryManager;
import net.minecraft.registry.RegistryOps;
import net.minecraft.registry.Registries;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Lit et interprète le data.json de marketplacemod (format : voir MarketStorage côté mod market —
 * "listings": [...], "saleHistory": { "<sellerUuid>": [...] }). Lecture seule, aucune classe du
 * mod market n'est importée : seul le format JSON est un contrat implicite entre les deux mods.
 */
public final class MarketDataParser {

    public record Snapshot(List<ListingSnapshot> listings, List<SaleSnapshot> sales) {
        public static final Snapshot EMPTY = new Snapshot(List.of(), List.of());
    }

    public static Snapshot parse(Path dataFile, DynamicRegistryManager registryManager) throws Exception {
        if (!Files.exists(dataFile)) {
            return Snapshot.EMPTY;
        }

        JsonObject root = JsonParser.parseString(Files.readString(dataFile, StandardCharsets.UTF_8)).getAsJsonObject();
        RegistryOps<NbtElement> nbtOps = registryManager.getOps(NbtOps.INSTANCE);

        List<ListingSnapshot> listings = new ArrayList<>();
        JsonArray listingsArray = root.getAsJsonArray("listings");
        if (listingsArray != null) {
            for (JsonElement elem : listingsArray) {
                JsonObject obj = elem.getAsJsonObject();
                UUID sellerUuid = UUID.fromString(obj.get("sellerUuid").getAsString());
                String sellerName = obj.get("sellerName").getAsString();
                int price = obj.get("price").getAsInt();
                String currency = obj.get("currency").getAsString();

                ItemStack item = decodeItem(obj.get("item").getAsString(), nbtOps);
                String itemId = Registries.ITEM.getId(item.getItem()).toString();
                String itemName = item.getName().getString();
                int itemCount = item.getCount();

                List<ContentEntry> contents = extractContents(item);

                UUID syntheticId = ListingSnapshot.computeSyntheticId(sellerUuid, itemId, itemName, itemCount, price, currency, contents);
                listings.add(new ListingSnapshot(syntheticId, sellerUuid, sellerName, itemId, itemName, itemCount, price, currency, contents));
            }
        }

        List<SaleSnapshot> sales = new ArrayList<>();
        JsonObject saleHistoryObj = root.getAsJsonObject("saleHistory");
        if (saleHistoryObj != null) {
            for (Map.Entry<String, JsonElement> entry : saleHistoryObj.entrySet()) {
                UUID sellerUuid = UUID.fromString(entry.getKey());
                for (JsonElement elem : entry.getValue().getAsJsonArray()) {
                    JsonObject obj = elem.getAsJsonObject();
                    UUID buyerUuid = UUID.fromString(obj.get("buyerUuid").getAsString());
                    String buyerName = obj.get("buyerName").getAsString();
                    int price = obj.get("price").getAsInt();
                    String currency = obj.get("currency").getAsString();
                    long timestamp = obj.get("timestamp").getAsLong();

                    ItemStack item = decodeItem(obj.get("item").getAsString(), nbtOps);
                    String itemId = Registries.ITEM.getId(item.getItem()).toString();
                    String itemName = item.getName().getString();
                    int itemCount = item.getCount();
                    List<ContentEntry> contents = extractContents(item);

                    // sellerName n'est pas stocké dans les entrées de saleHistory (seul l'UUID sert de clé) —
                    // on retombe sur le nom vu dans les annonces actives si dispo, sinon l'UUID en dernier recours.
                    String sellerName = findSellerName(listings, sellerUuid).orElse(sellerUuid.toString());

                    sales.add(new SaleSnapshot(sellerUuid, sellerName, buyerUuid, buyerName, itemId, itemName, itemCount, price, currency, timestamp, contents));
                }
            }
        }

        return new Snapshot(listings, sales);
    }

    /**
     * Contenu d'un conteneur (shulker box de toute couleur) via le composant minecraft:container.
     * Les stacks identiques sont additionnées. Les conteneurs imbriqués ne sont pas dépliés
     * (un shulker ne peut de toute façon pas en contenir un autre en vanilla).
     */
    private static List<ContentEntry> extractContents(ItemStack item) {
        ContainerComponent container = item.get(DataComponentTypes.CONTAINER);
        if (container == null) {
            return List.of();
        }
        Map<String, ContentEntry> merged = new LinkedHashMap<>();
        for (ItemStack inner : container.iterateNonEmpty()) {
            String id = Registries.ITEM.getId(inner.getItem()).toString();
            String name = inner.getName().getString();
            merged.merge(id + "|" + name,
                    new ContentEntry(id, name, inner.getCount()),
                    (a, b) -> new ContentEntry(a.itemId(), a.itemName(), a.count() + b.count()));
        }
        return List.copyOf(merged.values());
    }

    private static java.util.Optional<String> findSellerName(List<ListingSnapshot> listings, UUID sellerUuid) {
        return listings.stream().filter(l -> l.sellerUuid().equals(sellerUuid)).map(ListingSnapshot::sellerName).findFirst();
    }

    private static ItemStack decodeItem(String nbtProviderString, RegistryOps<NbtElement> nbtOps) throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        NbtElement nbt = NbtHelper.fromNbtProviderString(nbtProviderString);
        return ItemStack.CODEC.parse(nbtOps, nbt).getOrThrow();
    }

    private MarketDataParser() {}
}
