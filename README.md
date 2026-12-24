# Group Chat Games Telegram Bot

A Telegram bot for collecting Wordle, Connections, Krillion, and Chainle results privately, then calculating daily and weekly rankings separately for each group.

## Features

- Private copy-and-paste submissions with validation and confirmation.
- One global player identity and historical submission per Telegram user.
- Separate rankings and active-game settings for every group.
- Daily top-five leaderboards, weekly rankings, and Monday announcements.
- Private personal results and public group statistics.

## Example output

```text
📊 Today's Leaderboards

🟩 Wordle
1. Jack — 3 guesses
2. Jill — 4 guesses
3. Kim — 4 guesses

🟪 Connections
1. Kim — 4 categories, 1 mistake
2. Jack — 4 categories, 2 mistakes
```

## Requirements

- Java 17.
- Maven 3.8 or newer.
- A Telegram bot token from BotFather.

## Configuration

Create `.env` in the project root:

```dotenv
TELEGRAM_BOT_TOKEN=your_telegram_bot_token

WORDLE_REFERENCE_NUMBER=2004
WORDLE_REFERENCE_DATE=2026-12-14
CONNECTIONS_REFERENCE_NUMBER=1282
CONNECTIONS_REFERENCE_DATE=2026-12-14
KRILLION_REFERENCE_NUMBER=152
KRILLION_REFERENCE_DATE=2026-12-14
CHAINLE_REFERENCE_NUMBER=117
CHAINLE_REFERENCE_DATE=2026-12-14
```

Each reference pair anchors a known puzzle number to a date. The bot uses that anchor to calculate the expected puzzle number for later dates. Update a pair only when you establish a new trusted reference, or if a game changes its numbering scheme. `.env` is ignored by Git and must never be committed.

## Running

```bash
git clone https://github.com/shivamn05/group_chat_games.git
cd group_chat_games
mvn clean test
mvn exec:java -Dexec.mainClass=group_chat_games.Main
```

The bot uses `Asia/Singapore` for puzzle dates, week boundaries, and announcements.

## Group setup

When added to a group, the bot sends setup instructions. A player joins with:

```text
/start username
```

Group administrators configure active games with:

```text
/games
```

At least one game must remain active. Game selection is per group. Inactive games are excluded from that group’s daily leaderboards, weekly points, statistics, and Monday announcements, but remain available for private submissions used by other groups.

The bot does not need to be a group administrator for normal operation. It needs permission to send messages. Telegram administrators are required only to change active games with `/games`. Keep Telegram privacy mode enabled; the group buttons use commands, and game results are submitted privately.

## Private submissions

1. Open a private chat with the bot.
2. Send `/start` once.
3. Select a game or use `/submit`.
4. Paste the copied result.
5. Press `✅ Confirm`.

The bot saves one global submission per Telegram user, game, and puzzle date, then copies it into every group where that player is registered.

## Commands

Group commands:

```text
/daily       Show today’s active-game leaderboards
/weekly      Show the current weekly ranking
/statistics  Show group statistics
/games       Configure active games (administrators only)
```

Private commands:

```text
/start       Register or open the private menu
/submit      Submit a copied game result
/wordle      Submit a Wordle result
/connections Submit a Connections result
/krillion    Submit a Krillion result
/chainle     Submit a Chainle result
/me          Show personal results and group positions
/setname     Change the global leaderboard name
/help        Show instructions and scoring
/cancel      Cancel the current flow
```

## Reset times

- Wordle and Connections reset at 12:00 AM Singapore time.
- Krillion and Chainle reset at 1:00 PM Singapore time.
- Weeks run from Monday through Sunday.
- Weekly announcements run every Monday at 1:00 PM Singapore time.

## Scoring

Wordle:

```text
1–2 guesses     3 points
3–4 guesses     2 points
5–6 guesses     1 point
Did not solve   0 points
```

Connections weekly points are based on completed-puzzle wins:

```text
5+ wins    5 points
4 wins     4 points
3 wins     3 points
2 wins     2 points
1 win      1 point
0 wins     0 points
```

Unfinished Connections results are accepted but do not count as weekly wins.

Krillion and Chainle use cumulative weekly score rankings:

```text
1st       5 points
2nd       4 points
3rd       3 points
4th       2 points
5th       1 point
6th+      0 points
```

For Krillion and Chainle, cumulative weekly score means the sum of each player’s daily scores from Monday through Sunday. Higher cumulative score is better. A missed day contributes no score and does not remove earlier results.

### Tie-breaking

Daily rankings use game-specific performance first, then submission time:

- Wordle: successful results first, fewest guesses, then earliest submission.
- Connections: most categories solved, fewest mistakes, then earliest submission.
- Krillion and Chainle: highest score, then earliest submission.

Weekly rankings use total weekly points. Players with equal totals share the same rank. The next rank follows the standard competition-ranking format, such as `1, 1, 3`.

For Krillion and Chainle placement points, equal cumulative scores also share the same rank and receive the same points. The next player receives the standard competition rank. For example, two players tied for first both receive 5 points; the next player is third and receives 3 points.

## Data storage

SQLite databases are stored in `databases/`:

- `profiles.db` stores global profiles and historical submissions.
- `chat_<chat_id>.db` stores group memberships, group submissions, rankings, active games, and announcement records.

If the bot is removed from a group, that group database is deleted. Global profiles and historical submissions are preserved.

## Testing

Run the full automated suite with:

```bash
mvn clean test
```

Tests cover parser validation, Singapore time rules, score limits, duplicate submissions, group isolation, central-history backfill, active-game filtering, weekly scoring, statistics, announcement protection, and database deletion.

## Deployment notes

Keep the bot running continuously for scheduled Monday announcements. Restarting is safe because data is stored in SQLite and duplicate announcements are prevented per group and week.

For Railway, set the service variable `TELEGRAM_BOT_TOKEN` to the bot token and use `target/group-chat-games.jar` as the start artifact. The Maven package build creates an executable, dependency-inclusive jar with `group_chat_games.Main` as its entry point.

Java 17 is recommended. Java 25 may print SQLite native-access and Telegram/Jackson reflective-access warnings.
