package net.frienda.marketsync.model;

import java.util.List;
import java.util.UUID;

/** Une vente telle que lue dans "saleHistory" du data.json de marketplacemod. */
public record SaleSnapshot(
        UUID sellerUuid,
        String sellerName,
        UUID buyerUuid,
        String buyerName,
        String itemId,
        String itemName,
        int itemCount,
        int price,
        String currency,
        long timestamp,
        List<ContentEntry> contents
) {
}
