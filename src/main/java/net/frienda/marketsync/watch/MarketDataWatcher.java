package net.frienda.marketsync.watch;

import net.frienda.marketsync.FriendaTrackerMarket;
import net.frienda.marketsync.config.SyncConfig;
import net.frienda.marketsync.model.ListingSnapshot;
import net.frienda.marketsync.model.SaleSnapshot;
import net.frienda.marketsync.supabase.SupabaseClient;
import net.minecraft.registry.DynamicRegistryManager;

import java.nio.file.*;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;

/**
 * Surveille config/marketplace/data.json et pousse les changements vers Supabase, sans jamais
 * importer une classe de marketplacemod. Deux modes :
 *  - "instant" : WatchService Java NIO sur le dossier parent (réagit en quelques centaines de ms)
 *  - "polling" : relecture périodique (utile si le WatchService ne remonte rien de fiable, ce qui
 *    arrive parfois sur certains montages réseau/cloud)
 */
public class MarketDataWatcher {
    private final ScheduledExecutorService executor = Executors.newSingleThreadScheduledExecutor(r -> {
        Thread t = new Thread(r, "frienda-tracker-market-watcher");
        t.setDaemon(true);
        return t;
    });

    private DynamicRegistryManager registryManager;
    private Path dataFile;
    private SyncState state;

    private Map<java.util.UUID, ListingSnapshot> knownListings = new HashMap<>();
    private boolean primed = false; // true après le premier scan (évite de traiter le tout premier état comme des "annulations")

    private WatchService watchService;
    private ScheduledFuture<?> debounceTask;
    private Thread watchThread;

    public void start(DynamicRegistryManager registryManager) {
        this.registryManager = registryManager;
        this.dataFile = SyncConfig.getMarketDataPath();
        this.state = SyncState.load();

        // Premier scan immédiat, qu'on soit en mode instant ou polling
        scanNow();

        if (SyncConfig.isPollingMode()) {
            executor.scheduleWithFixedDelay(this::scanNow, SyncConfig.getPollingIntervalSeconds(),
                    SyncConfig.getPollingIntervalSeconds(), TimeUnit.SECONDS);
            FriendaTrackerMarket.LOGGER.info("[MarketSync] Mode polling actif (toutes les {}s).", SyncConfig.getPollingIntervalSeconds());
        } else {
            startWatchService();
        }
    }

    public void stop() {
        try {
            if (watchService != null) watchService.close();
        } catch (Exception ignored) {}
        if (watchThread != null) watchThread.interrupt();
        executor.shutdownNow();
    }

    private void startWatchService() {
        try {
            Path dir = dataFile.toAbsolutePath().getParent();
            Files.createDirectories(dir);
            watchService = FileSystems.getDefault().newWatchService();
            dir.register(watchService, StandardWatchEventKinds.ENTRY_MODIFY, StandardWatchEventKinds.ENTRY_CREATE);

            watchThread = new Thread(this::watchLoop, "frienda-tracker-market-fswatch");
            watchThread.setDaemon(true);
            watchThread.start();
            FriendaTrackerMarket.LOGGER.info("[MarketSync] Mode instant actif (WatchService sur {}).", dir);
        } catch (Exception e) {
            FriendaTrackerMarket.LOGGER.error("[MarketSync] Impossible de démarrer le WatchService, bascule en polling 15s.", e);
            executor.scheduleWithFixedDelay(this::scanNow, 15, 15, TimeUnit.SECONDS);
        }
    }

    private void watchLoop() {
        String targetName = dataFile.getFileName().toString();
        try {
            while (!Thread.currentThread().isInterrupted()) {
                WatchKey key = watchService.take(); // bloque jusqu'au prochain événement
                boolean relevant = false;
                for (WatchEvent<?> event : key.pollEvents()) {
                    Object ctx = event.context();
                    if (ctx != null && ctx.toString().equals(targetName)) {
                        relevant = true;
                    }
                }
                key.reset();

                if (relevant) {
                    // Debounce : on annule tout scan déjà planifié et on en replanifie un,
                    // pour ne lire le fichier qu'une fois l'écriture (atomique côté marketplacemod) terminée.
                    if (debounceTask != null) debounceTask.cancel(false);
                    debounceTask = executor.schedule(this::scanNow, SyncConfig.getDebounceMs(), TimeUnit.MILLISECONDS);
                }
            }
        } catch (ClosedWatchServiceException | InterruptedException ignored) {
            // arrêt normal
        }
    }

    private void scanNow() {
        try {
            MarketDataParser.Snapshot snapshot = MarketDataParser.parse(dataFile, registryManager);
            SupabaseClient client = SupabaseClient.getInstance();

            Map<java.util.UUID, ListingSnapshot> currentListings = new HashMap<>();
            for (ListingSnapshot listing : snapshot.listings()) {
                currentListings.put(listing.syntheticId(), listing);
            }

            // Ventes : tout ce qui est postérieur à la dernière synchro connue
            long maxTimestampThisRun = state.getLastSyncedSaleTimestamp();
            boolean anySale = false;
            for (SaleSnapshot sale : snapshot.sales()) {
                if (sale.timestamp() > state.getLastSyncedSaleTimestamp()) {
                    client.insertTransaction(sale);
                    if (sale.timestamp() > maxTimestampThisRun) maxTimestampThisRun = sale.timestamp();
                    anySale = true;
                }
            }
            if (anySale) {
                state.setLastSyncedSaleTimestamp(maxTimestampThisRun);
                state.save();
            }

            if (!primed) {
                // Premier scan : on envoie l'état actuel du marché tel quel (utile pour peupler
                // le tracker avec les annonces déjà en ligne), sans essayer de détecter des
                // annulations puisqu'on n'a rien à comparer.
                for (ListingSnapshot listing : currentListings.values()) {
                    client.upsertListing(listing);
                }
                primed = true;
            } else {
                // Nouvelles annonces
                for (ListingSnapshot listing : currentListings.values()) {
                    if (!knownListings.containsKey(listing.syntheticId())) {
                        client.upsertListing(listing);
                    }
                }
                // Annonces disparues : vendues (si une vente correspondante vient d'être vue) ou annulées
                for (ListingSnapshot previous : knownListings.values()) {
                    if (!currentListings.containsKey(previous.syntheticId())) {
                        boolean matchedBySale = snapshot.sales().stream().anyMatch(s ->
                                s.timestamp() > 0
                                        && s.sellerUuid().equals(previous.sellerUuid())
                                        && s.itemId().equals(previous.itemId())
                                        && s.itemCount() == previous.itemCount()
                                        && s.price() == previous.price()
                                        && s.currency().equals(previous.currency()));
                        client.closeListing(previous.syntheticId(), matchedBySale ? "sold" : "cancelled");
                    }
                }
            }

            knownListings = currentListings;
        } catch (Exception e) {
            FriendaTrackerMarket.LOGGER.error("[MarketSync] Échec de lecture/traitement de {}", dataFile, e);
        }
    }
}
