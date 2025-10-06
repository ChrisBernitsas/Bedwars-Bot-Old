package com.bedwarsbot.logging;

import com.bedwarsbot.logging.model.TickSnapshot;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;

/**
 * Collects per-tick snapshots and forwards them to the session manager.
 */
public class TickCollector {
    private final SessionManager sessionManager;
    private final SnapshotBuilder snapshotBuilder;
    private final ComplianceMonitor complianceMonitor;

    public TickCollector(SessionManager sessionManager) {
        this.sessionManager = sessionManager;
        this.snapshotBuilder = new SnapshotBuilder(new InputRecorder());
        this.complianceMonitor = new ComplianceMonitor();
    }

    @SubscribeEvent
    public void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        if (!sessionManager.isActive()) {
            return;
        }
        TickSnapshot snapshot = snapshotBuilder.buildSnapshot();
        if (snapshot != null) {
            snapshot.setComplianceWarnings(complianceMonitor.inspect(snapshot));
            sessionManager.enqueueSnapshot(snapshot);
        }
    }
}
