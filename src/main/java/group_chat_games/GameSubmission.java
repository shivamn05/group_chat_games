package group_chat_games;

import java.time.LocalDate;

public record GameSubmission(
        String game, int puzzleNumber, LocalDate puzzleDate, Integer score,
        Integer guesses, Integer categoriesSolved, Integer mistakes,
        boolean win, String rawText) { }
