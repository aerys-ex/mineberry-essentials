package com.mineberry.essentials.modules;

/**
 * One immutable response to one /airdrop request. Captured while the module lock is held, before any callback or
 * waypoint work, so the prose, conversion and inserted location all describe the same request generation and state.
 */
public record AirdropResponse(
        long requestId,
        String answer,
        int x,
        int y,
        int z,
        String level,
        boolean gotLine,
        boolean live,
        boolean addWaypoint,
        CoordConvert.Dim convertTo) {

    public static final String NO_ANSWER =
            "The server did not answer /airdrop. Are you on the right game mode? Tournament Mode also blocks commands.";

    /** Call only with the airdrop module lock held. */
    public static AirdropResponse capture(long requestId, AirdropParser.State state, long now,
                                          boolean addWaypoint, CoordConvert.Dim convertTo, boolean gotLine) {
        return new AirdropResponse(requestId, gotLine ? state.summary(now) : NO_ANSWER,
                state.x, state.y, state.z, state.level, gotLine, gotLine && state.live(now), addWaypoint, convertTo);
    }

    public boolean shouldMark() {
        return addWaypoint && gotLine;
    }

    public AirdropWaypointRules.Target normalWaypoint() {
        return AirdropWaypointRules.normal(x, y, z, level);
    }

    public AirdropWaypointRules.Target convertedWaypoint(CoordConvert.Result result) {
        return AirdropWaypointRules.converted(result, y, level);
    }
}
