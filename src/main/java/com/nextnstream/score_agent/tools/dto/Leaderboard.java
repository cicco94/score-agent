package com.nextnstream.score_agent.tools.dto;

import java.util.List;

/**
 * Answer of the {@code get_leaderboard} tool.
 *
 * @param gameId identifier of the game
 * @param top10  up to 10 entries, highest first; empty when the game has no scores
 * @param player the requested player's position, {@code null} when no player was asked for
 */
public record Leaderboard(long gameId, List<LeaderboardEntry> top10, PlayerPosition player) {
}
