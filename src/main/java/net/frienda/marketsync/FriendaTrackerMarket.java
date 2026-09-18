package net.frienda.marketsync;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.frienda.marketsync.config.SyncConfig;
import net.frienda.marketsync.watch.MarketDataWatcher;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class FriendaTrackerMarket implements ModInitializer {
    public static final Logger LOGGER = LoggerFactory.getLogger("frienda-tracker-market");

    private final MarketDataWatcher watcher = new MarketDataWatcher();

    @Override
    public void onInitialize() {
        SyncConfig.load();

        ServerLifecycleEvents.SERVER_STARTED.register(server -> {
            if (SyncConfig.isEnabled()) {
                watcher.start(server.getRegistryManager());
            }
        });

        ServerLifecycleEvents.SERVER_STOPPING.register(server -> watcher.stop());
    }
}
