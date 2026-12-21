package com.nextnstream.score_agent.tools;

import com.nextnstream.score_agent.client.ScoreManagerClient;
import com.nextnstream.score_agent.client.dto.Score;
import com.nextnstream.score_agent.tools.dto.Leaderboard;
import com.nextnstream.score_agent.tools.dto.LeaderboardEntry;
import com.nextnstream.score_agent.tools.dto.PlayerPosition;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class LeaderboardToolsTest {

    @Mock
    private ScoreManagerClient scoreManagerClient;

    @InjectMocks
    private LeaderboardTools leaderboardTools;

    @Test
    void shouldRankTheTop10WhenNoPlayerIsGiven() {
        when(scoreManagerClient.getScores(1L, "")).thenReturn(scores(3));

        Leaderboard result = leaderboardTools.getLeaderboard(1L, null);

        assertThat(result.top10()).containsExactly(
                new LeaderboardEntry(1, "player1", 990L),
                new LeaderboardEntry(2, "player2", 980L),
                new LeaderboardEntry(3, "player3", 970L));
        assertThat(result.player()).isNull();
    }

    @Test
    void shouldTreatABlankUsernameAsNoPlayer() {
        when(scoreManagerClient.getScores(1L, "")).thenReturn(scores(1));

        assertThat(leaderboardTools.getLeaderboard(1L, "  ").player()).isNull();
        verify(scoreManagerClient).getScores(1L, "");
    }

    @Test
    void shouldGiveTheRankOfAPlayerInTheTop10() {
        when(scoreManagerClient.getScores(1L, "player2")).thenReturn(scores(10));

        Leaderboard result = leaderboardTools.getLeaderboard(1L, "player2");

        assertThat(result.player()).isEqualTo(new PlayerPosition("player2", true, 980L, true, 2, 0L));
    }

    @Test
    void shouldSayHowFarAPlayerIsFromTheTop10() {
        // top 10 from 990 down to 900, then the player's best (850) appended by score-manager as 11th entry
        List<Score> scores = new ArrayList<>(scores(10));
        scores.add(new Score(1L, "late", 850L));
        when(scoreManagerClient.getScores(1L, "late")).thenReturn(scores);

        Leaderboard result = leaderboardTools.getLeaderboard(1L, "late");

        assertThat(result.top10()).hasSize(10).extracting(LeaderboardEntry::username).doesNotContain("late");
        assertThat(result.player()).isEqualTo(new PlayerPosition("late", true, 850L, false, null, 51L));
    }

    @Test
    void shouldSayWhenThePlayerHasNoScore() {
        when(scoreManagerClient.getScores(1L, "nobody")).thenReturn(scores(5));

        assertThat(leaderboardTools.getLeaderboard(1L, "nobody").player())
                .isEqualTo(PlayerPosition.notFound("nobody"));
    }

    @Test
    void shouldReturnAnEmptyLeaderboardForAGameWithoutScores() {
        when(scoreManagerClient.getScores(9L, "cicco94")).thenReturn(List.of());

        Leaderboard result = leaderboardTools.getLeaderboard(9L, "cicco94");

        assertThat(result.top10()).isEmpty();
        assertThat(result.player().found()).isFalse();
    }

    /** {@code count} scores of game 1: player1 = 990, player2 = 980, … */
    private static List<Score> scores(final int count) {
        List<Score> scores = new ArrayList<>();
        for (int i = 1; i <= count; i++) {
            scores.add(new Score(1L, "player" + i, 1000L - i * 10L));
        }
        return scores;
    }
}
