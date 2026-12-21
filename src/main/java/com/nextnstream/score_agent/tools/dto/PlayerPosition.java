package com.nextnstream.score_agent.tools.dto;

/**
 * Where the requested player stands, as far as score-manager's API can tell.
 *
 * <p>The API returns the top 10 plus the player's best score, so the exact position is known only inside
 * the top 10: outside it, {@code rank} is {@code null} and {@code pointsToTop10} says how far the player is.</p>
 *
 * @param username      player name
 * @param found         whether the player has at least one score in the game
 * @param bestScore     the player's best score, {@code null} when not found
 * @param inTop10       whether that score is in the top 10
 * @param rank          position in the top 10, {@code null} when outside it or not found
 * @param pointsToTop10 points needed to beat the current 10th score; 0 when already in the top 10,
 *                      {@code null} when not found
 */
public record PlayerPosition(String username, boolean found, Long bestScore, boolean inTop10,
                             Integer rank, Long pointsToTop10) {

    public static PlayerPosition notFound(final String username) {
        return new PlayerPosition(username, false, null, false, null, null);
    }
}
