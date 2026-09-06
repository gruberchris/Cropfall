package org.chrisgruber.cropfall.server;

/**
 * Phase-0 stub. No netcode in v1; this sketches the future authoritative protocol
 * (NetTank-style PREFIX;fields text) so farm-common stays server-compatible.
 */
public final class ProtocolSketch {
    private ProtocolSketch() {}

    public static final String CONNECT = "CON";
    public static final String FARM_SNAPSHOT = "FAR";
    public static final String PLOT_UPDATE = "PLU";
    public static final String ACTION = "ACT";
    public static final String BALANCE = "BAL";
}
