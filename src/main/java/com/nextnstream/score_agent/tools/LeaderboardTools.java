package com.nextnstream.score_agent.tools;

import com.nextnstream.score_agent.client.ScoreManagerClient;
import com.nextnstream.score_agent.client.dto.Score;
import com.nextnstream.score_agent.tools.dto.Leaderboard;
import com.nextnstream.score_agent.tools.dto.LeaderboardEntry;
import com.nextnstream.score_agent.tools.dto.PlayerPosition;
import lombok.RequiredArgsConstructor;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.util.List;
import java.util.stream.IntStream;

/**
 * Tools the model can call to read leaderboards from score-manager.
 *
 * <p>The model never calls score-manager itself: it asks to call a {@link Tool} method, Spring AI runs it
 * and sends the result back to the model. Read-only by design: the agent cannot store scores.</p>
 *
 * <p>The description of each tool and parameter is written for the model: it is how the model decides
 * when to call the tool and what to pass.</p>
 */
@Component
@RequiredArgsConstructor
public class LeaderboardTools {
    private static final int TOP_SIZE = 10;

    private final ScoreManagerClient scoreManagerClient;

    /**
     * Top 10 of a game and, optionally, where a player stands.
     *
     * @param gameId   identifier of the game
     * @param username player to locate, or {@code null}/blank for the top 10 only
     * @return the ranked top 10 and the player's position
     */
    @Tool(name = "get_leaderboard", description = """
            Returns the top 10 of a game, highest score first, each entry with its rank (1 = first).
            Pass a username to also get where that player stands: inTop10, rank (only inside the top 10),
            bestScore and pointsToTop10 (points needed to enter the top 10).
            Use it for "who is first in game 1?", "show the leaderboard of game 2",
            "is cicco94 in the top 10 of game 1?", "how far is cicco94 from the top 10?".
            If player.found is false, the player has no score in that game.""")
    public Leaderboard getLeaderboard(
            @ToolParam(description = "Numeric identifier of the game, e.g. 1") final long gameId,
            @ToolParam(description = "Player name, case-sensitive, e.g. cicco94. Omit it to get only the top 10.",
                    required = false) final String username) {
        boolean withPlayer = StringUtils.hasText(username);
        List<Score> scores = scoreManagerClient.getScores(gameId, withPlayer ? username : "");

        List<Score> top = scores.subList(0, Math.min(TOP_SIZE, scores.size()));
        List<LeaderboardEntry> top10 = IntStream.range(0, top.size())
                .mapToObj(i -> new LeaderboardEntry(i + 1, top.get(i).username(), top.get(i).score()))
                .toList();

        return new Leaderboard(gameId, top10, withPlayer ? positionOf(username, scores, top10) : null);
    }

    /**
     * score-manager appends the player's best score as an 11th entry only when the player is not in the
     * top 10, so: 11 entries = outside the top 10; otherwise the player is in the top 10 or has no score.
     */
    private static PlayerPosition positionOf(final String username, final List<Score> scores,
                                             final List<LeaderboardEntry> top10) {
        if (scores.size() > TOP_SIZE) {
            long bestScore = scores.getLast().score();
            long tenthScore = top10.getLast().score();
            return new PlayerPosition(username, true, bestScore, false, null, Math.max(0, tenthScore - bestScore + 1));
        }
        return top10.stream()
                .filter(entry -> entry.username().equals(username))
                .findFirst()
                .map(entry -> new PlayerPosition(username, true, entry.score(), true, entry.rank(), 0L))
                .orElseGet(() -> PlayerPosition.notFound(username));
    }
}
