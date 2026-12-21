package net.frienda.marketsync.model;

/** Une ligne du contenu d'un conteneur (shulker box, etc.) : objet + quantité totale. */
public record ContentEntry(String itemId, String itemName, int count) {
}
