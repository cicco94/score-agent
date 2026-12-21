package com.nextnstream.score_agent.client.dto;

/**
 * A score as returned by score-manager's {@code GET /scores}.
 *
 * @param gameId   identifier of the game
 * @param username player name
 * @param score    points obtained (higher is better)
 */
public record Score(Long gameId, String username, Long score) {
}
