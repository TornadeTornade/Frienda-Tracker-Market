package net.frienda.marketsync.model;

import java.util.UUID;

/**
 * Une annonce active telle que lue dans "listings" du data.json de marketplacemod.
 * Comme ce mod (dans sa version d'origine, non modifiée) n'attribue pas d'identifiant
 * stable à ses annonces, on en génère un nous-mêmes (déterministe, recalculé identique
 * à chaque lecture tant que l'annonce n'a pas changé) pour pouvoir la suivre entre deux
 * scans et l'utiliser comme listing_uid côté Supabase.
 */
public record ListingSnapshot(
        UUID syntheticId,
        UUID sellerUuid,
        String sellerName,
        String itemId,
        String itemName,
        int itemCount,
        int price,
        String currency
) {
    public static UUID computeSyntheticId(UUID sellerUuid, String itemId, String itemName, int itemCount, int price, String currency) {
        String key = String.join("|", sellerUuid.toString(), itemId, itemName, String.valueOf(itemCount), String.valueOf(price), currency);
        return UUID.nameUUIDFromBytes(key.getBytes(java.nio.charset.StandardCharsets.UTF_8));
    }
}
