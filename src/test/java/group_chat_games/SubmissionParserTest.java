package group_chat_games;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class SubmissionParserTest {
    @Test
    void parsesWinningWordle() {
        int puzzle = puzzle("wordle");
        GameSubmission result = SubmissionParser.parse("Wordle " + puzzle + " 6/6\n⬛🟧⬛⬛⬛");
        assertEquals("wordle", result.game());
        assertEquals(puzzle, result.puzzleNumber());
        assertEquals(6, result.guesses());
        assertTrue(result.win());
    }

    @Test
    void parsesFailedWordle() {
        GameSubmission result = SubmissionParser.parse("Wordle " + puzzle("wordle") + " X/6\n⬛⬛⬛⬛⬛");
        assertNull(result.guesses());
        assertFalse(result.win());
    }

    @Test
    void parsesConnectionsWithNoCategoriesSolved() {
        GameSubmission result = SubmissionParser.parse("Connections\nPuzzle #" + puzzle("connections") + "\n🟨🟩🟨🟨\n🟨🟩🟨🟨\n🟨🟩🟨🟨\n🟨🟩🟨🟨\n");
        assertEquals("connections", result.game());
        assertEquals(0, result.categoriesSolved());
        assertEquals(4, result.mistakes());
        assertFalse(result.win());
    }

    @Test
    void parsesConnectionsWithThreeCategoriesAndOneMistake() {
        GameSubmission result = SubmissionParser.parse("Connections\nPuzzle #" + puzzle("connections") + "\n🟪🟪🟪🟪\n🟨🟨🟨🟨\n🟩🟦🟩🟩\n🟦🟦🟦🟦\n");
        assertEquals(3, result.categoriesSolved());
        assertEquals(1, result.mistakes());
        assertFalse(result.win());
    }

    @Test
    void rejectsConnectionsWithInconsistentExplicitMistakes() {
        String result = "Connections\nPuzzle #" + puzzle("connections") + "\n🟪🟪🟪🟪\n🟨🟨🟨🟨\n🟩🟩🟩🟩\n🟦🟦🟦🟦\n5 mistakes completed";
        assertThrows(IllegalArgumentException.class, () -> SubmissionParser.parse(result));
    }

    @Test
    void rejectsKrillionAboveMaximum() {
        assertThrows(IllegalArgumentException.class, () -> SubmissionParser.parse("Krillion #" + puzzle("krillion") + "\n701\n🦑"));
    }

    @Test
    void rejectsChainleAboveMaximum() {
        assertThrows(IllegalArgumentException.class, () -> SubmissionParser.parse("Chainle #" + puzzle("chainle") + " · 5,001 🔗"));
    }

    @Test
    void parsesKrillionAndChainleScores() {
        assertEquals(395, SubmissionParser.parse("Krillion #" + puzzle("krillion") + " 🦐\n395\n🦑").score());
        assertEquals(2979, SubmissionParser.parse("Chainle #" + puzzle("chainle") + " · 2,979 🔗").score());
    }

    private int puzzle(String game) {
        Integer puzzle = PuzzleNumbers.expected(game, BusinessTime.puzzleDate(game));
        assertNotNull(puzzle, game + " puzzle reference must be configured for parser tests");
        return puzzle;
    }
}
