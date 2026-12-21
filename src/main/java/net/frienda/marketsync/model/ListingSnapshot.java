package net.frienda.marketsync.model;

import java.util.List;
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
        String currency,
        List<ContentEntry> contents
) {
    public static UUID computeSyntheticId(UUID sellerUuid, String itemId, String itemName, int itemCount, int price, String currency, List<ContentEntry> contents) {
        String key = String.join("|", sellerUuid.toString(), itemId, itemName, String.valueOf(itemCount), String.valueOf(price), currency);
        // Deux shulkers identiques mais au contenu différent doivent avoir des ids différents.
        // Contenu vide => clé inchangée (les ids des annonces existantes ne bougent pas).
        if (contents != null && !contents.isEmpty()) {
            key += "|" + contents;
        }
        return UUID.nameUUIDFromBytes(key.getBytes(java.nio.charset.StandardCharsets.UTF_8));
    }
}
