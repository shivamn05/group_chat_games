package group_chat_games;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class SubmissionParserTest {
    @Test
    void parsesWinningWordle() {
        GameSubmission result = SubmissionParser.parse("Wordle 2,011 6/6\n⬛🟧⬛⬛⬛");
        assertEquals("wordle", result.game());
        assertEquals(2011, result.puzzleNumber());
        assertEquals(6, result.guesses());
        assertTrue(result.win());
    }

    @Test
    void parsesFailedWordle() {
        GameSubmission result = SubmissionParser.parse("Wordle 2,011 X/6\n⬛⬛⬛⬛⬛");
        assertNull(result.guesses());
        assertFalse(result.win());
    }

    @Test
    void parsesConnectionsWithNoCategoriesSolved() {
        GameSubmission result = SubmissionParser.parse("""
                Connections
                Puzzle #1289
                🟨🟩🟨🟨
                🟨🟩🟨🟨
                🟨🟩🟨🟨
                🟨🟩🟨🟨
                """);
        assertEquals("connections", result.game());
        assertEquals(0, result.categoriesSolved());
        assertEquals(4, result.mistakes());
        assertFalse(result.win());
    }

    @Test
    void parsesConnectionsWithThreeCategoriesAndOneMistake() {
        GameSubmission result = SubmissionParser.parse("""
                Connections
                Puzzle #1289
                🟪🟪🟪🟪
                🟨🟨🟨🟨
                🟩🟦🟩🟩
                🟦🟦🟦🟦
                """);
        assertEquals(3, result.categoriesSolved());
        assertEquals(1, result.mistakes());
        assertFalse(result.win());
    }

    @Test
    void rejectsConnectionsWithInconsistentExplicitMistakes() {
        String result = "Connections\nPuzzle #1289\n🟪🟪🟪🟪\n🟨🟨🟨🟨\n🟩🟩🟩🟩\n🟦🟦🟦🟦\n5 mistakes completed";
        assertThrows(IllegalArgumentException.class, () -> SubmissionParser.parse(result));
    }

    @Test
    void rejectsKrillionAboveMaximum() {
        assertThrows(IllegalArgumentException.class, () -> SubmissionParser.parse("Krillion #159\n701\n🦑"));
    }

    @Test
    void rejectsChainleAboveMaximum() {
        assertThrows(IllegalArgumentException.class, () -> SubmissionParser.parse("Chainle #124 · 5,001 🔗"));
    }

    @Test
    void parsesKrillionAndChainleScores() {
        assertEquals(395, SubmissionParser.parse("Krillion #159 🦐\n395\n🦑").score());
        assertEquals(2979, SubmissionParser.parse("Chainle #124 · 2,979 🔗").score());
    }
}
