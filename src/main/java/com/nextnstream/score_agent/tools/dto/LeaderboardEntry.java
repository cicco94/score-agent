package com.nextnstream.score_agent.tools.dto;

/**
 * One row of a leaderboard, as given to the model.
 *
 * @param rank     position, starting from 1 (computed here: small models often miscount list items)
 * @param username player name
 * @param score    points obtained (higher is better)
 */
public record LeaderboardEntry(int rank, String username, long score) {
}
