package com.bedwarsbot.logging.model;

import java.util.Collections;
import java.util.List;

/**
 * Store information about the player's current team.
 */
public class TeamState {
    public final String name;
    public final String colorCode;
    public final List<String> teammates;

    public TeamState(String name, String colorCode, List<String> teammates) {
        this.name = name;
        this.colorCode = colorCode;
        this.teammates = teammates == null ? Collections.emptyList() : teammates;
    }
}
