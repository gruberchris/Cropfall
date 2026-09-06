package org.chrisgruber.cropfall.server;

import org.chrisgruber.cropfall.common.sim.CropType;
import org.chrisgruber.cropfall.common.sim.PlotState;

/**
 * Text wire encoder/decoder for authoritative game server protocol.
 * Line-delimited ASCII frames with space-separated arguments.
 */
public final class ProtocolCodec {
    private static final String NONE = "NONE";

    private ProtocolCodec() {}

    /** Encode a typed message into a wire protocol line (without trailing newline). */
    public static String encode(FarmMessage msg) {
        return switch (msg) {
            case FarmMessage.Connect c ->
                    ProtocolSketch.CONNECT + " " + c.playerId();
            case FarmMessage.FarmSnapshot f ->
                    ProtocolSketch.FARM_SNAPSHOT + " " + f.width() + " " + f.depth()
                            + " " + f.coins() + " " + f.xp() + " " + f.level();
            case FarmMessage.PlotUpdate p ->
                    ProtocolSketch.PLOT_UPDATE + " " + p.x() + " " + p.z() + " "
                            + p.state().name() + " "
                            + (p.crop() != null ? p.crop().name() : NONE) + " "
                            + (p.watered() ? "1" : "0") + " "
                            + p.readyAtMillis() + " " + p.witherAtMillis();
            case FarmMessage.PlayerAction a ->
                    ProtocolSketch.ACTION + " " + a.x() + " " + a.z() + " "
                            + a.action().name() + " "
                            + (a.crop() != null ? a.crop().name() : NONE);
            case FarmMessage.BalanceUpdate b ->
                    ProtocolSketch.BALANCE + " " + b.coins() + " " + b.xp() + " " + b.level();
            case FarmMessage.ErrorMessage e ->
                    "ERR " + e.code() + (e.message().isBlank() ? "" : " " + e.message());
        };
    }

    /** Decode a single wire protocol line into a typed message. */
    public static FarmMessage decode(String line) throws ProtocolException {
        if (line == null || line.isBlank()) {
            throw new ProtocolException("Empty or null protocol line");
        }
        String trimmed = line.trim();
        String[] tokens = trimmed.split(" ", 2);
        String cmd = tokens[0];
        String rest = tokens.length > 1 ? tokens[1] : "";

        try {
            return switch (cmd) {
                case ProtocolSketch.CONNECT -> parseConnect(rest);
                case ProtocolSketch.FARM_SNAPSHOT -> parseFarmSnapshot(rest);
                case ProtocolSketch.PLOT_UPDATE -> parsePlotUpdate(rest);
                case ProtocolSketch.ACTION -> parsePlayerAction(rest);
                case ProtocolSketch.BALANCE -> parseBalance(rest);
                case "ERR" -> parseError(rest);
                default -> throw new ProtocolException("Unknown command prefix: " + cmd);
            };
        } catch (NumberFormatException e) {
            throw new ProtocolException("Malformed numeric value in line: " + line, e);
        } catch (IllegalArgumentException e) {
            throw new ProtocolException("Invalid argument in line: " + line + ": " + e.getMessage(), e);
        }
    }

    private static FarmMessage.Connect parseConnect(String rest) throws ProtocolException {
        if (rest.isBlank()) throw new ProtocolException("CON requires playerId");
        return new FarmMessage.Connect(rest.trim());
    }

    private static FarmMessage.FarmSnapshot parseFarmSnapshot(String rest) throws ProtocolException {
        String[] parts = rest.split(" ");
        if (parts.length != 5) {
            throw new ProtocolException("FAR requires width depth coins xp level");
        }
        int w = Integer.parseInt(parts[0]);
        int d = Integer.parseInt(parts[1]);
        long coins = Long.parseLong(parts[2]);
        long xp = Long.parseLong(parts[3]);
        int lvl = Integer.parseInt(parts[4]);
        return new FarmMessage.FarmSnapshot(w, d, coins, xp, lvl);
    }

    private static FarmMessage.PlotUpdate parsePlotUpdate(String rest) throws ProtocolException {
        String[] parts = rest.split(" ");
        if (parts.length != 7) {
            throw new ProtocolException("PLU requires x z state crop watered readyMillis witherMillis");
        }
        int x = Integer.parseInt(parts[0]);
        int z = Integer.parseInt(parts[1]);
        PlotState state = PlotState.valueOf(parts[2]);
        CropType crop = parts[3].equals(NONE) ? null : CropType.valueOf(parts[3]);
        boolean watered = parts[4].equals("1");
        long readyAt = Long.parseLong(parts[5]);
        long witherAt = Long.parseLong(parts[6]);
        return new FarmMessage.PlotUpdate(x, z, state, crop, watered, readyAt, witherAt);
    }

    private static FarmMessage.PlayerAction parsePlayerAction(String rest) throws ProtocolException {
        String[] parts = rest.split(" ");
        if (parts.length != 4) {
            throw new ProtocolException("ACT requires x z action crop");
        }
        int x = Integer.parseInt(parts[0]);
        int z = Integer.parseInt(parts[1]);
        ActionType action = ActionType.valueOf(parts[2]);
        CropType crop = parts[3].equals(NONE) ? null : CropType.valueOf(parts[3]);
        return new FarmMessage.PlayerAction(x, z, action, crop);
    }

    private static FarmMessage.BalanceUpdate parseBalance(String rest) throws ProtocolException {
        String[] parts = rest.split(" ");
        if (parts.length != 3) {
            throw new ProtocolException("BAL requires coins xp level");
        }
        long coins = Long.parseLong(parts[0]);
        long xp = Long.parseLong(parts[1]);
        int lvl = Integer.parseInt(parts[2]);
        return new FarmMessage.BalanceUpdate(coins, xp, lvl);
    }

    private static FarmMessage.ErrorMessage parseError(String rest) throws ProtocolException {
        if (rest.isBlank()) throw new ProtocolException("ERR requires code");
        String[] parts = rest.split(" ", 2);
        String code = parts[0];
        String msg = parts.length > 1 ? parts[1] : "";
        return new FarmMessage.ErrorMessage(code, msg);
    }
}
