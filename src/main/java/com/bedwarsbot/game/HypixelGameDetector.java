package com.bedwarsbot.game;

import com.bedwarsbot.logging.SessionManager;
import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.EntityPlayerSP;
import net.minecraft.client.multiplayer.WorldClient;
import net.minecraft.scoreboard.Score;
import net.minecraft.scoreboard.ScoreObjective;
import net.minecraft.scoreboard.ScorePlayerTeam;
import net.minecraft.scoreboard.Scoreboard;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;

import java.util.ArrayList;
import java.util.List;

/**
 * Detects Hypixel Bedwars game lifecycle using scoreboard/sidebar cues.
 * Minimal and non-invasive: does not send packets or automate inputs.
 */
public class HypixelGameDetector {
    public enum Phase {
        NOT_CONNECTED,
        LOBBY,
        BEDWARS_LOBBY,
        BEDWARS_INGAME
    }

    private final Minecraft mc = Minecraft.getMinecraft();
    private final SessionManager sessionManager;
    private boolean autoLog;
    private Phase phase = Phase.NOT_CONNECTED;
    private String lastSidebarTitle = "";

    public HypixelGameDetector(SessionManager sessionManager, boolean autoLog) {
        this.sessionManager = sessionManager;
        this.autoLog = autoLog;
    }

    public void setAutoLog(boolean enabled) {
        this.autoLog = enabled;
    }

    public boolean isAutoLog() {
        return autoLog;
    }

    public Phase getPhase() {
        return phase;
    }

    @SubscribeEvent
    public void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        WorldClient world = mc.theWorld;
        EntityPlayerSP player = mc.thePlayer;
        if (world == null || player == null) {
            transitionTo(Phase.NOT_CONNECTED);
            return;
        }

        // Sidebar / scoreboard analysis
        Scoreboard sb = world.getScoreboard();
        ScoreObjective obj = sb.getObjectiveInDisplaySlot(1);
        String title = obj != null ? stripColors(obj.getDisplayName()) : "";
        List<String> lines = getSidebarLines(sb, obj);

        boolean looksLikeBedwars = title.toLowerCase().contains("bed wars");

        // Team membership present implies we're in a game or queued lobby
        ScorePlayerTeam playerTeam = sb.getPlayersTeam(player.getName());
        boolean hasTeam = playerTeam != null;

        if (!looksLikeBedwars) {
            transitionTo(Phase.LOBBY);
            return;
        }

        // Rough heuristic: if we have a team and sidebar has diamond/emeraldbed timers, consider in-game
        boolean hasTimers = containsAny(lines, "diamond", "emerald", "bed", "generator");

        if (hasTeam && hasTimers) {
            transitionTo(Phase.BEDWARS_INGAME);
        } else {
            transitionTo(Phase.BEDWARS_LOBBY);
        }

        lastSidebarTitle = title;
    }

    private void transitionTo(Phase next) {
        if (this.phase == next) return;
        Phase prev = this.phase;
        this.phase = next;

        // Auto logging hooks
        if (autoLog) {
            if (prev != Phase.BEDWARS_INGAME && next == Phase.BEDWARS_INGAME) {
                if (!sessionManager.isActive()) sessionManager.startSession();
            }
            if (prev == Phase.BEDWARS_INGAME && (next == Phase.LOBBY || next == Phase.NOT_CONNECTED)) {
                if (sessionManager.isActive()) sessionManager.stopSession();
            }
        }
    }

    private static String stripColors(String s) {
        return s == null ? "" : s.replaceAll("\u00A7[0-9A-FK-ORa-fk-or]", "");
    }

    private static List<String> getSidebarLines(Scoreboard sb, ScoreObjective obj) {
        List<String> out = new ArrayList<>();
        if (sb == null || obj == null) return out;
        List<Score> scores = new ArrayList<>(sb.getSortedScores(obj));
        scores.removeIf(sc -> sc.getPlayerName() == null || sc.getPlayerName().startsWith("#"));
        int max = Math.min(15, scores.size());
        for (int i = max - 1; i >= 0; i--) {
            Score sc = scores.get(i);
            String raw = ScorePlayerTeam.formatPlayerName(sb.getPlayersTeam(sc.getPlayerName()), sc.getPlayerName());
            out.add(stripColors(raw).toLowerCase());
        }
        return out;
    }

    private static boolean containsAny(List<String> lines, String... needles) {
        for (String line : lines) {
            for (String n : needles) {
                if (line.contains(n)) return true;
            }
        }
        return false;
    }
}

