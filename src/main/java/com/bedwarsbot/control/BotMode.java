package com.bedwarsbot.control;

/**
 * Explicit operating modes for the client. Only ASSIST and AUTONOMOUS may
 * execute a safety-approved input frame.
 */
public enum BotMode {
    DISABLED(false, false),
    OBSERVE(false, true),
    SHADOW(false, true),
    ASSIST(true, true),
    AUTONOMOUS(true, true);

    private final boolean permitsControl;
    private final boolean permitsObservation;

    BotMode(boolean permitsControl, boolean permitsObservation) {
        this.permitsControl = permitsControl;
        this.permitsObservation = permitsObservation;
    }

    public boolean permitsControl() {
        return permitsControl;
    }

    public boolean permitsObservation() {
        return permitsObservation;
    }
}
