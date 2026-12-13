package com.vabanque.engine;

import com.vabanque.common.ErrorCode;
import com.vabanque.common.GameException;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.random.RandomGenerator;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class GameEngineTest {

    private static final String HOST_KEY = "host-secret";
    private static final String HOST = "s-host";
    private static final String A = "s-a";
    private static final String B = "s-b";
    private static final String C = "s-c";
    /** First question of round 1 (value 100). */
    private static final String Q1 = "q-0-0-0";
    private static final String Q2 = "q-0-0-1";
    /** Defaults with a 300 ms question countdown, so it equals the minimum latency lead. */
    private static final GameSettings SHORT_COUNTDOWN = withCountdown(300);

    private final Map<String, ClockProfile> clocks = new HashMap<>();
    /** Draws index {@link #drawnChooser} as the first chooser. */
    private int drawnChooser;
    private GameEngine engine = newEngine(SHORT_COUNTDOWN);
    private Effects fx = new Effects();

    @Nested
    class Lobby {

        @Test
        void playersJoinInOrderUpToFour() {
            engine.join(A, "Ania", null);
            engine.join(B, "  Bartek  ", null);
            engine.join(C, "Celina", null);
            engine.join("s-d", "Darek", null);

            assertError(() -> engine.join("s-e", "Ewa", null), ErrorCode.ROOM_FULL);
            assertThat(nicknames()).containsExactly("Ania", "Bartek", "Celina", "Darek");
            assertThat(engine.stateVersion()).isEqualTo(4);
        }

        @Test
        void nicknameIsValidatedAndUniqueIgnoringCase() {
            engine.join(A, "Ania", null);

            assertError(() -> engine.join(B, "ANIA", null), ErrorCode.NICK_TAKEN);
            assertError(() -> engine.join(B, "   ", null), ErrorCode.INVALID_NICKNAME);
            assertError(() -> engine.join(B, null, null), ErrorCode.INVALID_NICKNAME);
            assertError(() -> engine.join(B, "<script>", null), ErrorCode.INVALID_NICKNAME);
            assertError(() -> engine.join(B, "a".repeat(21), null), ErrorCode.INVALID_NICKNAME);
        }

        @Test
        void joinFromSameSessionIsIdempotent() {
            GameEngine.JoinResult first = engine.join(A, "Ania", null);
            GameEngine.JoinResult again = engine.join(A, "Inny", null);

            assertThat(again.playerId()).isEqualTo(first.playerId());
            assertThat(again.newlyJoined()).isFalse();
            assertThat(engine.stateVersion()).isEqualTo(1);
        }

        @Test
        void disconnectInLobbyFreesTheSeat() {
            engine.join(A, "Ania", null);
            engine.join(B, "Bartek", null);

            engine.disconnect(A);

            assertThat(nicknames()).containsExactly("Bartek");
        }

        @Test
        void startRequiresAttachedHostAndTwoConnectedPlayers() {
            engine.join(A, "Ania", null);

            assertError(() -> engine.start(HOST, fx), ErrorCode.NOT_HOST);
            assertError(() -> engine.attachHost("wrong", HOST, "host-user"), ErrorCode.NOT_HOST);
            engine.attachHost(HOST_KEY, HOST, "host-user");
            assertError(() -> engine.start(A, fx), ErrorCode.NOT_HOST);
            assertError(() -> engine.start(HOST, fx), ErrorCode.NOT_ENOUGH_PLAYERS);

            engine.join(B, "Bartek", null);
            engine.start(HOST, fx);

            RoomSnapshot snapshot = engine.snapshot(false);
            assertThat(snapshot.phase()).isEqualTo(GamePhase.BOARD);
            assertThat(snapshot.round().categories()).hasSize(1);
            assertThat(eventTypes()).containsExactly(GameEvents.GAME_STARTED);
            assertError(() -> engine.join(C, "Celina", null), ErrorCode.GAME_ALREADY_STARTED);
        }

        @Test
        void firstChooserIsDrawnAmongConnectedPlayers() {
            drawnChooser = 1;
            engine.join(A, "Ania", null);
            engine.join(B, "Bartek", null);
            engine.join(C, "Celina", null);
            engine.disconnect(A); // lobby: frees the seat, Bartek and Celina remain

            startGame();

            assertThat(engine.snapshot(false).chooserPlayerId()).isEqualTo(id("Celina"));
        }

        @Test
        void playerRejoinsDuringGameWithToken() {
            String token = engine.join(A, "Ania", null).rejoinToken();
            engine.join(B, "Bartek", null);
            startGame();
            engine.disconnect(A);
            assertThat(engine.snapshot(false).players().getFirst().connected()).isFalse();

            GameEngine.JoinResult back = engine.join("s-a2", "cokolwiek", token);

            assertThat(back.playerId()).isEqualTo(id("Ania"));
            assertThat(engine.snapshot(false).players().getFirst().connected()).isTrue();
            assertError(() -> engine.join("s-x", "Nowy", "bad-token"), ErrorCode.GAME_ALREADY_STARTED);
        }
    }

    @Nested
    class Choosing {

        @Test
        void chooserPicksAndAThreeSecondCountdownStarts() {
            engine = newEngine(GameSettings.defaults());
            twoPlayerGame(); // Ania chooses

            engine.selectQuestion(A, Q1, 1000, fx);

            RoomSnapshot.QuestionView q = engine.snapshot(false).activeQuestion();
            assertThat(engine.phase()).isEqualTo(GamePhase.BUZZER_OPEN);
            assertThat(q.armId()).isEqualTo(1);
            assertThat(q.opensAt()).isEqualTo(4000.0);
            assertThat(q.closesAt()).isEqualTo(11_000.0);
            assertThat(q.answer()).isNull();
            assertThat(engine.snapshot(true).activeQuestion().answer()).isEqualTo("Wisła");
            assertThat(fx.timers()).containsExactly(
                    new Effects.Timer(11_000, new TimerKey(TimerKey.Kind.BUZZER_TIMEOUT, Q1, 1)),
                    // No clock profiles: the minimal 50 ms before the unlock.
                    new Effects.Timer(3950, new TimerKey(TimerKey.Kind.PROMPT_RELEASE, Q1, 1)));
        }

        @Test
        void onlyTheChooserMayPick() {
            twoPlayerGame(); // Ania chooses

            assertError(() -> engine.selectQuestion(B, Q1, 1000, fx), ErrorCode.NOT_YOUR_TURN);
            assertError(() -> engine.selectQuestion(HOST, Q1, 1000, fx), ErrorCode.NOT_YOUR_TURN);
            assertError(() -> engine.selectQuestion(A, "q-9-9-9", 1000, fx), ErrorCode.QUESTION_NOT_FOUND);
            assertThat(engine.phase()).isEqualTo(GamePhase.BOARD);
        }

        @Test
        void hostPicksForADisconnectedChooser() {
            twoPlayerGame();
            engine.disconnect(A);

            engine.selectQuestion(HOST, Q1, 1000, fx);

            assertThat(engine.phase()).isEqualTo(GamePhase.BUZZER_OPEN);
        }

        @Test
        void correctAnswerPassesTheChoice() {
            twoPlayerGame();
            engine.selectQuestion(A, Q1, 1000, fx);
            engine.buzz(B, Q1, 1, 1500, 1500, fx);
            engine.buzz(A, Q1, 1, 1520, 1520, fx);

            engine.answerResult(HOST, Q1, id("Bartek"), true, 2000, fx);

            assertThat(engine.snapshot(false).chooserPlayerId()).isEqualTo(id("Bartek"));
            assertError(() -> engine.selectQuestion(A, Q2, 3000, fx), ErrorCode.NOT_YOUR_TURN);
            engine.selectQuestion(B, Q2, 3000, fx);
            assertThat(engine.phase()).isEqualTo(GamePhase.BUZZER_OPEN);
        }

        @Test
        void chooserStaysWhenNobodyAnswersCorrectly() {
            twoPlayerGame();
            engine.selectQuestion(A, Q1, 1000, fx);
            engine.buzz(B, Q1, 1, 1500, 1500, fx);
            engine.buzz(A, Q1, 1, 1520, 1520, fx);
            engine.answerResult(HOST, Q1, id("Bartek"), false, 2000, fx);
            engine.buzz(A, Q1, 2, 2500, 2500, fx);
            engine.answerResult(HOST, Q1, id("Ania"), false, 3000, fx); // all wrong → reveal
            engine.continueGame(HOST, 0, fx);

            assertThat(engine.snapshot(false).chooserPlayerId()).isEqualTo(id("Ania"));

            engine.selectQuestion(A, Q2, 4000, fx);
            engine.onTimer(new TimerKey(TimerKey.Kind.BUZZER_TIMEOUT, Q2, 1), 11_300, fx); // nobody buzzed
            engine.continueGame(HOST, 0, fx);

            assertThat(engine.snapshot(false).chooserPlayerId()).isEqualTo(id("Ania"));
        }

        @Test
        void chooserCarriesOverToTheNextRound() {
            twoPlayerGame();
            engine.selectQuestion(A, Q1, 1000, fx);
            engine.buzz(B, Q1, 1, 1500, 1500, fx);
            engine.buzz(A, Q1, 1, 1520, 1520, fx);
            engine.answerResult(HOST, Q1, id("Bartek"), true, 2000, fx);
            skip(B, Q2);
            assertThat(engine.phase()).isEqualTo(GamePhase.ROUND_END);

            engine.continueGame(HOST, 0, fx);

            RoomSnapshot snapshot = engine.snapshot(false);
            assertThat(snapshot.round().index()).isEqualTo(1);
            assertThat(snapshot.chooserPlayerId()).isEqualTo(id("Bartek"));
        }
    }

    @Nested
    class QuestionFlow {

        @Test
        void leadTimeCoversTheSlowestPlayerIfLongerThanTheCountdown() {
            clocks.put(A, profile(20, 0));
            clocks.put(B, profile(400, 100));
            twoPlayerGame();
            engine.selectQuestion(A, Q1, 1000, fx);
            assertThat(opensAt()).isEqualTo(1650.0); // max(300 countdown, 400 + 2 * 100 + 50)
        }

        @Test
        void playersGetThePromptOnlyShortlyBeforeTheUnlock() {
            clocks.put(A, profile(40, 5));
            clocks.put(B, profile(100, 10));
            twoPlayerGame();
            fx = new Effects();
            engine.selectQuestion(A, Q1, 1000, fx);

            // During the countdown only the host has the prompt; players cannot read it early.
            assertThat(engine.snapshot(false).activeQuestion().prompt()).isNull();
            assertThat(engine.snapshot(true).activeQuestion().prompt()).isNotBlank();

            // Released 100/2 + 2 * 10 + 50 = 120 ms before the unlock at 1300.
            Effects.Timer release = fx.timers().stream()
                    .filter(t -> t.key().kind() == TimerKey.Kind.PROMPT_RELEASE).findFirst().orElseThrow();
            assertThat(release.atMs()).isEqualTo(1180.0);
            long version = engine.stateVersion();
            engine.onTimer(release.key(), release.atMs(), new Effects());

            assertThat(engine.snapshot(false).activeQuestion().prompt()).isNotBlank();
            assertThat(engine.stateVersion()).as("players get a new snapshot").isGreaterThan(version);
        }

        @Test
        void correctAnswerScores() {
            twoPlayerGame();
            engine.selectQuestion(A, Q1, 1000, fx);

            engine.buzz(B, Q1, 1, 1500, 1500, fx);
            engine.buzz(A, Q1, 1, 1520, 1520, fx); // both buzzed: arbitration closes at once

            assertThat(engine.phase()).isEqualTo(GamePhase.ANSWERING);
            RoomSnapshot.QuestionView q = engine.snapshot(false).activeQuestion();
            assertThat(q.answeringPlayerId()).isEqualTo(id("Bartek"));
            assertThat(q.ranking()).extracting(RoomSnapshot.BuzzResult::playerId)
                    .containsExactly(id("Bartek"), id("Ania"));
            assertThat(q.ranking().getFirst().reactionMs()).isEqualTo(200.0);

            engine.answerResult(HOST, Q1, id("Bartek"), true, 2000, fx);

            RoomSnapshot snapshot = engine.snapshot(false);
            assertThat(snapshot.phase()).isEqualTo(GamePhase.BOARD);
            assertThat(score("Bartek")).isEqualTo(100);
            assertThat(snapshot.round().categories().getFirst().cells().getFirst().used()).isTrue();
            assertError(() -> engine.selectQuestion(B, Q1, 3000, fx), ErrorCode.QUESTION_USED);
        }

        @Test
        void wrongAnswerDeductsAndReopensForTheOthers() {
            twoPlayerGame();
            engine.selectQuestion(A, Q1, 1000, fx);
            engine.buzz(A, Q1, 1, 1400, 1400, fx);
            engine.buzz(B, Q1, 1, 1450, 1450, fx);
            assertThat(answering()).isEqualTo(id("Ania"));

            fx = new Effects();
            engine.answerResult(HOST, Q1, id("Ania"), false, 3000, fx);

            assertThat(score("Ania")).isEqualTo(-100);
            assertThat(engine.phase()).isEqualTo(GamePhase.BUZZER_OPEN);
            RoomSnapshot.QuestionView q = engine.snapshot(false).activeQuestion();
            assertThat(q.armId()).isEqualTo(2);
            assertThat(q.opensAt()).isEqualTo(3300.0); // re-opening: latency lead only, no countdown
            assertThat(q.eligiblePlayerIds()).containsExactly(id("Bartek"));
            assertError(() -> engine.buzz(A, Q1, 2, 3400, 3400, fx), ErrorCode.ALREADY_ATTEMPTED);

            engine.buzz(B, Q1, 2, 3500, 3500, fx);
            engine.answerResult(HOST, Q1, id("Bartek"), false, 4000, fx);

            assertThat(engine.phase()).isEqualTo(GamePhase.QUESTION_REVEAL);
            assertThat(engine.snapshot(false).activeQuestion().answer()).isEqualTo("Wisła");
            assertThat(score("Bartek")).isEqualTo(-100);
        }

        @Test
        void judgingAnotherPlayerThanTheAnsweringOneIsRejected() {
            twoPlayerGame();
            engine.selectQuestion(A, Q1, 1000, fx);
            engine.buzz(A, Q1, 1, 1400, 1400, fx);
            engine.buzz(B, Q1, 1, 1450, 1450, fx);

            assertError(() -> engine.answerResult(HOST, Q1, id("Bartek"), true, 2000, fx), ErrorCode.STALE_COMMAND);
            assertError(() -> engine.answerResult(A, Q1, id("Ania"), true, 2000, fx), ErrorCode.NOT_HOST);
        }

        @Test
        void nobodyBuzzesUntilTimeout() {
            twoPlayerGame();
            engine.selectQuestion(A, Q1, 1000, fx);

            engine.onTimer(new TimerKey(TimerKey.Kind.BUZZER_TIMEOUT, Q1, 99), 8300, fx); // stale arm
            assertThat(engine.phase()).isEqualTo(GamePhase.BUZZER_OPEN);

            engine.onTimer(new TimerKey(TimerKey.Kind.BUZZER_TIMEOUT, Q1, 1), 8300, fx);
            assertThat(engine.phase()).isEqualTo(GamePhase.QUESTION_REVEAL);

            engine.continueGame(HOST, 0, fx);
            assertThat(engine.phase()).isEqualTo(GamePhase.BOARD);
            assertThat(engine.snapshot(false).activeQuestion()).isNull();
        }

        @Test
        void hostCanSkipAQuestion() {
            twoPlayerGame();
            engine.selectQuestion(A, Q1, 1000, fx);

            assertError(() -> engine.reveal(A, fx), ErrorCode.NOT_HOST);
            engine.reveal(HOST, fx);

            assertThat(engine.phase()).isEqualTo(GamePhase.QUESTION_REVEAL);
            assertThat(eventTypes()).contains(GameEvents.QUESTION_CLOSED);
        }

        @Test
        void roundsAdvanceToGameOver() {
            twoPlayerGame();
            skip(A, Q1);
            skip(A, Q2);
            assertThat(engine.phase()).isEqualTo(GamePhase.ROUND_END);

            engine.continueGame(HOST, 0, fx);
            RoomSnapshot snapshot = engine.snapshot(false);
            assertThat(snapshot.phase()).isEqualTo(GamePhase.BOARD);
            assertThat(snapshot.round().index()).isEqualTo(1);
            assertThat(snapshot.round().type()).isEqualTo(BoardDocument.RoundType.DOUBLE);

            skip(A, "q-1-0-0");
            engine.continueGame(HOST, 0, fx);
            assertThat(engine.phase()).isEqualTo(GamePhase.GAME_OVER);
            assertThat(eventTypes()).contains(GameEvents.GAME_OVER);
        }
    }

    @Nested
    class BuzzArbitration {

        @Test
        void slowerPlayerWhoPressedEarlierWinsWithinTheWindow() {
            clocks.put(A, profile(20, 0));   // compensation budget 15 ms
            clocks.put(B, profile(180, 0));  // compensation budget 95 ms
            clocks.put(C, profile(20, 0));
            threePlayerGame();
            engine.selectQuestion(A, Q1, 1000, fx);
            assertThat(opensAt()).isEqualTo(1300.0);

            fx = new Effects();
            engine.buzz(A, Q1, 1, 1500, 1510, fx); // pressed 1500, arrived 1510
            assertThat(engine.phase()).isEqualTo(GamePhase.BUZZER_ARBITRATION);
            // window = largest budget among players still waiting (B: 95) + 10
            Effects.Timer close = fx.timers().getFirst();
            assertThat(close.atMs()).isEqualTo(1615.0);

            engine.buzz(B, Q1, 1, 1470, 1560, fx); // pressed 30 ms earlier, arrived 50 ms later
            assertThat(engine.phase()).isEqualTo(GamePhase.BUZZER_ARBITRATION); // C has not buzzed

            engine.onTimer(close.key(), close.atMs(), fx);

            assertThat(answering()).isEqualTo(id("Bartek"));
            assertThat(engine.snapshot(false).activeQuestion().ranking())
                    .containsExactly(new RoomSnapshot.BuzzResult(id("Bartek"), 170),
                            new RoomSnapshot.BuzzResult(id("Ania"), 200));
        }

        @Test
        void clockOffsetIsAppliedToClientTimestamps() {
            clocks.put(A, new ClockProfile(-50_000, 20, 0, 8)); // client clock 50 s ahead
            clocks.put(B, profile(20, 0));
            twoPlayerGame();
            engine.selectQuestion(A, Q1, 1000, fx);

            engine.buzz(A, Q1, 1, 51_480, 1490, fx); // 51 480 client = 1 480 server
            engine.buzz(B, Q1, 1, 1485, 1495, fx);

            assertThat(answering()).isEqualTo(id("Ania"));
            assertThat(engine.snapshot(false).activeQuestion().ranking().getFirst().reactionMs()).isEqualTo(180.0);
        }

        @Test
        void forgedEarlyTimestampGainsAtMostTheCompensationBudget() {
            clocks.put(A, profile(20, 0)); // budget 15 ms
            clocks.put(B, profile(20, 0));
            twoPlayerGame();
            engine.selectQuestion(A, Q1, 1000, fx);

            engine.buzz(A, Q1, 1, 1300, 1600, fx); // claims to have pressed exactly at opensAt
            engine.buzz(B, Q1, 1, 1550, 1560, fx); // honest press at 1550

            assertThat(answering()).isEqualTo(id("Bartek"));
            assertThat(engine.snapshot(false).activeQuestion().ranking())
                    .extracting(RoomSnapshot.BuzzResult::reactionMs)
                    .containsExactly(250.0, 285.0); // A was clamped to 1600 - 15
        }

        @Test
        void reactionsFasterThanTheHumanFloorTieAndArrivalDecides() {
            clocks.put(A, profile(20, 0));
            clocks.put(B, profile(20, 0));
            twoPlayerGame();
            engine.selectQuestion(A, Q1, 1000, fx);

            engine.buzz(A, Q1, 1, 1310, 1325, fx); // 10 ms reaction, arrived later
            engine.buzz(B, Q1, 1, 1305, 1315, fx); // 5 ms reaction, arrived earlier

            assertThat(answering()).isEqualTo(id("Bartek"));
        }

        @Test
        void exactTieIsBrokenByArrivalTime() {
            twoPlayerGame();
            engine.selectQuestion(A, Q1, 1000, fx);

            engine.buzz(B, Q1, 1, 1500, 1500, fx);
            engine.buzz(A, Q1, 1, 1500, 1500, fx);

            assertThat(answering()).isEqualTo(id("Bartek")); // same time → earlier arrival sequence
        }

        @Test
        void duplicateAndStaleBuzzesAreRejected() {
            threePlayerGame();
            engine.selectQuestion(A, Q1, 1000, fx);
            engine.buzz(A, Q1, 1, 1500, 1500, fx);

            assertError(() -> engine.buzz(A, Q1, 1, 1510, 1510, fx), ErrorCode.DUPLICATE_BUZZ);
            assertError(() -> engine.buzz(B, Q1, 0, 1510, 1510, fx), ErrorCode.STALE_COMMAND);
            assertError(() -> engine.buzz(B, Q2, 1, 1510, 1510, fx), ErrorCode.INVALID_PHASE);
            assertError(() -> engine.buzz(HOST, Q1, 1, 1510, 1510, fx), ErrorCode.NOT_A_PLAYER);
        }
    }

    @Nested
    class TypedAnswers {

        /** Ania wins the buzzer on Q1 (value 100); Bartek has not tried. */
        private void aniaAnswering() {
            twoPlayerGame();
            engine.selectQuestion(A, Q1, 1000, fx);
            engine.buzz(A, Q1, 1, 1400, 1400, fx);
            engine.buzz(B, Q1, 1, 1450, 1450, fx);
            fx = new Effects();
        }

        @Test
        void correctTypedAnswerScoresAndPassesTheChoice() {
            aniaAnswering();

            engine.submitAnswer(A, Q1, "  wisla ", 2000, fx);

            assertThat(score("Ania")).isEqualTo(100);
            assertThat(engine.phase()).isEqualTo(GamePhase.BOARD);
            assertThat(engine.snapshot(false).chooserPlayerId()).isEqualTo(id("Ania"));
            assertThat(fx.events()).anySatisfy(e -> assertThat(e.payload())
                    .isEqualTo(new GameEvents.AnswerResult(Q1, id("Ania"), "wisla", true, 100, 100)));
        }

        @Test
        void alternativeAnswerIsAccepted() {
            aniaAnswering();

            engine.submitAnswer(A, Q1, "Vistula", 2000, fx);

            assertThat(score("Ania")).isEqualTo(100);
        }

        @Test
        void wrongTypedAnswerDeductsAndReopensWithTheAttemptVisible() {
            aniaAnswering();

            engine.submitAnswer(A, Q1, "Odra", 2000, fx);

            assertThat(score("Ania")).isEqualTo(-100);
            assertThat(engine.phase()).isEqualTo(GamePhase.BUZZER_OPEN);
            assertThat(engine.snapshot(false).activeQuestion().attempts())
                    .containsExactly(new RoomSnapshot.AnswerAttempt(id("Ania"), "Odra", false));
        }

        @Test
        void onlyTheAnsweringPlayerMayAnswerOnce() {
            aniaAnswering();

            assertError(() -> engine.submitAnswer(B, Q1, "Wisła", 2000, fx), ErrorCode.NOT_YOUR_TURN);
            assertError(() -> engine.submitAnswer(A, Q2, "Wisła", 2000, fx), ErrorCode.STALE_COMMAND);
            assertError(() -> engine.submitAnswer(A, Q1, "   ", 2000, fx), ErrorCode.BAD_REQUEST);
            assertError(() -> engine.submitAnswer(A, Q1, "x".repeat(101), 2000, fx), ErrorCode.BAD_REQUEST);

            engine.submitAnswer(A, Q1, "Odra", 2000, fx);
            assertError(() -> engine.submitAnswer(A, Q1, "Wisła", 2100, fx), ErrorCode.INVALID_PHASE);
        }

        @Test
        void noAnswerInTimeCountsAsWrong() {
            twoPlayerGame();
            engine.selectQuestion(A, Q1, 1000, fx);
            engine.buzz(A, Q1, 1, 1400, 1400, fx);
            fx = new Effects();
            engine.buzz(B, Q1, 1, 1450, 1450, fx); // closes arbitration → answer timer
            Effects.Timer timeout = fx.timers().getFirst();
            assertThat(timeout).isEqualTo(new Effects.Timer(1450 + 15_000,
                    new TimerKey(TimerKey.Kind.ANSWER_TIMEOUT, Q1, 1)));

            engine.onTimer(timeout.key(), timeout.atMs(), fx);

            assertThat(score("Ania")).isEqualTo(-100);
            assertThat(engine.phase()).isEqualTo(GamePhase.BUZZER_OPEN);
            assertThat(engine.snapshot(false).activeQuestion().attempts())
                    .containsExactly(new RoomSnapshot.AnswerAttempt(id("Ania"), null, false));

            engine.onTimer(timeout.key(), timeout.atMs(), fx); // stale (armId changed): ignored
            assertThat(score("Ania")).isEqualTo(-100);
        }
    }

    @Nested
    class Final {

        /**
         * Ania +100 in round 1; in round 2 Bartek answers Rysy (400) right or wrong.
         * Ends in FINAL_WAGER started at 5000 (wager deadline 35 000).
         */
        private void reachFinal(boolean bartekCorrect) {
            twoPlayerGame();
            engine.selectQuestion(A, Q1, 1000, fx);
            engine.buzz(A, Q1, 1, 1400, 1400, fx);
            engine.buzz(B, Q1, 1, 1450, 1450, fx);
            engine.submitAnswer(A, Q1, "Wisła", 2000, fx);
            skip(A, Q2);
            engine.continueGame(HOST, 2500, fx); // → round 2

            engine.selectQuestion(A, "q-1-0-0", 3000, fx);
            engine.buzz(B, "q-1-0-0", 1, 3400, 3400, fx);
            engine.buzz(A, "q-1-0-0", 1, 3450, 3450, fx);
            if (bartekCorrect) {
                engine.submitAnswer(B, "q-1-0-0", "Rysy", 4000, fx); // → ROUND_END
            } else {
                engine.submitAnswer(B, "q-1-0-0", "Giewont", 4000, fx);
                engine.reveal(HOST, fx);
                engine.continueGame(HOST, 4500, fx); // → ROUND_END
            }
            assertThat(engine.phase()).isEqualTo(GamePhase.ROUND_END);
            fx = new Effects();
            engine.continueGame(HOST, 5000, fx);
        }

        @Test
        void onlyPlayersWithPositiveScorePlayAndThePromptIsWithheld() {
            reachFinal(false); // Ania 100, Bartek −400

            RoomSnapshot.FinalView fin = engine.snapshot(false).finalRound();
            assertThat(engine.phase()).isEqualTo(GamePhase.FINAL_WAGER);
            assertThat(fin.categoryTitle()).isEqualTo("Fin");
            assertThat(fin.prompt()).isNull();
            assertThat(fin.answer()).isNull();
            assertThat(engine.snapshot(true).finalRound().answer()).isEqualTo("Gagarin");
            assertThat(fin.deadline()).isEqualTo(35_000.0);
            assertThat(fin.entries()).extracting(RoomSnapshot.FinalEntryView::playerId).containsExactly(id("Ania"));
            assertThat(fx.timers()).containsExactly(new Effects.Timer(35_000,
                    new TimerKey(TimerKey.Kind.FINAL_WAGER_TIMEOUT, "final", 0)));
            assertError(() -> engine.submitWager(B, 0, 6000, fx), ErrorCode.NOT_ELIGIBLE);
        }

        @Test
        void wagersAreValidatedAndSecret() {
            reachFinal(true); // Ania 100, Bartek 400

            assertError(() -> engine.submitWager(A, 101, 6000, fx), ErrorCode.INVALID_WAGER);
            assertError(() -> engine.submitWager(A, -1, 6000, fx), ErrorCode.INVALID_WAGER);
            engine.submitWager(A, 100, 6000, fx);
            assertError(() -> engine.submitWager(A, 50, 6000, fx), ErrorCode.ALREADY_SUBMITTED);

            RoomSnapshot.FinalEntryView ania = engine.snapshot(true).finalRound().entries().getFirst();
            assertThat(ania.wagered()).isTrue();
            assertThat(ania.wager()).isNull(); // secret even for the host
            assertThat(engine.phase()).isEqualTo(GamePhase.FINAL_WAGER); // Bartek has not wagered
        }

        @Test
        void fullFinalIsRevealedLowestScoreFirst() {
            reachFinal(true); // Ania 100, Bartek 400
            engine.submitWager(A, 100, 6000, fx);
            engine.submitWager(B, 300, 7000, fx);

            RoomSnapshot.FinalView answering = engine.snapshot(false).finalRound();
            assertThat(engine.phase()).isEqualTo(GamePhase.FINAL_ANSWERING);
            assertThat(answering.prompt()).isEqualTo("PF");
            assertThat(answering.deadline()).isEqualTo(37_000.0);

            engine.submitAnswer(A, "final", "gagarin", 8000, fx);
            assertError(() -> engine.submitAnswer(A, "final", "x", 8000, fx), ErrorCode.ALREADY_SUBMITTED);
            engine.submitAnswer(B, "final", "Armstrong", 9000, fx);

            RoomSnapshot.FinalView reveal = engine.snapshot(false).finalRound();
            assertThat(engine.phase()).isEqualTo(GamePhase.FINAL_REVEAL);
            assertThat(reveal.answer()).isEqualTo("Gagarin");
            assertThat(reveal.entries()).allSatisfy(e -> {
                assertThat(e.revealed()).isFalse();
                assertThat(e.answer()).isNull();
            });

            engine.continueGame(HOST, 10_000, fx); // Ania (lower score) first
            assertThat(score("Ania")).isEqualTo(200);
            assertThat(score("Bartek")).isEqualTo(400);
            assertThat(engine.snapshot(false).finalRound().entries().getFirst())
                    .isEqualTo(new RoomSnapshot.FinalEntryView(id("Ania"), true, true, true, 100, "gagarin", true, 100));

            engine.continueGame(HOST, 11_000, fx);
            assertThat(score("Bartek")).isEqualTo(100);

            fx = new Effects();
            engine.continueGame(HOST, 12_000, fx);
            assertThat(engine.phase()).isEqualTo(GamePhase.GAME_OVER);
            assertThat(eventTypes()).containsExactly(GameEvents.GAME_OVER);
        }

        @Test
        void missingWagersAndAnswersTimeOut() {
            reachFinal(true);
            engine.submitWager(B, 400, 6000, fx);

            engine.onTimer(new TimerKey(TimerKey.Kind.FINAL_WAGER_TIMEOUT, "final", 0), 35_000, fx);
            assertThat(engine.phase()).isEqualTo(GamePhase.FINAL_ANSWERING);
            engine.submitAnswer(B, "final", "Gagarin", 36_000, fx);

            engine.onTimer(new TimerKey(TimerKey.Kind.FINAL_ANSWER_TIMEOUT, "final", 0), 65_000, fx);
            assertThat(engine.phase()).isEqualTo(GamePhase.FINAL_REVEAL);

            engine.continueGame(HOST, 66_000, fx);
            assertThat(engine.snapshot(false).finalRound().entries().getFirst())
                    .isEqualTo(new RoomSnapshot.FinalEntryView(id("Ania"), true, false, true, 0, null, false, 0));
            assertThat(score("Ania")).isEqualTo(100);
            engine.continueGame(HOST, 67_000, fx);
            assertThat(score("Bartek")).isEqualTo(800);
        }
    }

    @Nested
    class FalseStarts {

        @Test
        void pressDuringTheCountdownLocksThePlayer() {
            twoPlayerGame();
            engine.selectQuestion(A, Q1, 1000, fx); // opensAt 1300

            fx = new Effects();
            engine.buzz(A, Q1, 1, 1100, 1100, fx);

            assertThat(eventTypes()).containsExactly(GameEvents.FALSE_START);
            assertThat(engine.phase()).isEqualTo(GamePhase.BUZZER_OPEN);
            assertThat(engine.snapshot(false).players().getFirst().lockedUntil()).isEqualTo(2600.0);
            assertError(() -> engine.buzz(A, Q1, 1, 1400, 1400, fx), ErrorCode.LOCKED_OUT);

            // Locked players are not waited for: B is the only unlocked player, arbitration closes at once.
            engine.buzz(B, Q1, 1, 1500, 1500, fx);
            assertThat(engine.phase()).isEqualTo(GamePhase.ANSWERING);
            assertThat(answering()).isEqualTo(id("Bartek"));
        }

        @Test
        void playerCanBuzzOnceTheLockoutIsOver() {
            twoPlayerGame();
            engine.selectQuestion(A, Q1, 1000, fx);
            engine.buzz(A, Q1, 1, 1100, 1100, fx); // locked until 2600

            engine.buzz(A, Q1, 1, 2700, 2700, fx);

            assertThat(engine.phase()).isEqualTo(GamePhase.BUZZER_ARBITRATION);
        }

        @Test
        void timestampBeforeOpensAtIsAFalseStartEvenIfPacketCameLater() {
            clocks.put(A, profile(400, 0)); // budget capped at 150 ms
            twoPlayerGame();
            engine.selectQuestion(A, Q1, 1000, fx);
            double opensAt = opensAt();

            fx = new Effects();
            engine.buzz(A, Q1, 1, opensAt - 100, opensAt + 20, fx);

            assertThat(eventTypes()).containsExactly(GameEvents.FALSE_START);
        }

        @Test
        void smallSyncErrorWithinToleranceIsNotAFalseStart() {
            clocks.put(A, profile(40, 0));
            twoPlayerGame();
            engine.selectQuestion(A, Q1, 1000, fx);
            double opensAt = opensAt();

            engine.buzz(A, Q1, 1, opensAt - 5, opensAt + 15, fx);

            assertThat(engine.phase()).isEqualTo(GamePhase.BUZZER_ARBITRATION);
        }
    }

    // --- fixtures ---------------------------------------------------------------------------------

    private GameEngine newEngine(GameSettings settings) {
        RandomGenerator draw = new RandomGenerator() {
            @Override
            public long nextLong() {
                return 0;
            }

            @Override
            public int nextInt(int bound) {
                return drawnChooser;
            }
        };
        return new GameEngine("123456", HOST_KEY, board(), settings,
                session -> clocks.getOrDefault(session, ClockProfile.NONE), draw);
    }

    private static GameSettings withCountdown(double countdownMs) {
        GameSettings d = GameSettings.defaults();
        return new GameSettings(countdownMs, d.falseStartLockoutMs(), d.buzzerTimeoutMs(), d.answerTimeoutMs(),
                d.maxCompensationMs(), d.falseStartToleranceMs(), d.minReactionMs(), d.leadMinMs(), d.leadMaxMs(),
                d.windowMinMs(), d.windowMaxMs(), d.finalWagerTimeoutMs(), d.finalAnswerTimeoutMs());
    }

    /** Ania (A) and Bartek (B); Ania is the first chooser. */
    private void twoPlayerGame() {
        engine.join(A, "Ania", null);
        engine.join(B, "Bartek", null);
        startGame();
    }

    private void threePlayerGame() {
        engine.join(A, "Ania", null);
        engine.join(B, "Bartek", null);
        engine.join(C, "Celina", null);
        startGame();
    }

    private void startGame() {
        engine.attachHost(HOST_KEY, HOST, "host-user");
        engine.start(HOST, fx);
        fx = new Effects();
    }

    private void skip(String chooserSession, String questionId) {
        engine.selectQuestion(chooserSession, questionId, 0, fx);
        engine.reveal(HOST, fx);
        engine.continueGame(HOST, 0, fx);
    }

    private static ClockProfile profile(double rttMs, double jitterMs) {
        return new ClockProfile(0, rttMs, jitterMs, 8);
    }

    private double opensAt() {
        return engine.snapshot(false).activeQuestion().opensAt();
    }

    private String answering() {
        return engine.snapshot(false).activeQuestion().answeringPlayerId();
    }

    private String id(String nickname) {
        return engine.snapshot(false).players().stream()
                .filter(p -> p.nickname().equals(nickname)).findFirst().orElseThrow().id();
    }

    private int score(String nickname) {
        return engine.snapshot(false).players().stream()
                .filter(p -> p.nickname().equals(nickname)).findFirst().orElseThrow().score();
    }

    private List<String> nicknames() {
        return engine.snapshot(false).players().stream().map(RoomSnapshot.Participant::nickname).toList();
    }

    private List<String> eventTypes() {
        return fx.events().stream().map(Effects.Event::type).toList();
    }

    private static void assertError(Runnable action, ErrorCode code) {
        assertThatThrownBy(action::run)
                .isInstanceOf(GameException.class)
                .extracting(e -> ((GameException) e).code())
                .isEqualTo(code);
    }

    /** Round 1: one category with two questions; round 2: one category with one question; final ignored. */
    private static BoardDocument board() {
        return new BoardDocument(1, "Test", null, List.of(
                new BoardDocument.Round(BoardDocument.RoundType.SINGLE, List.of(
                        new BoardDocument.Category("Kat", List.of(
                                new BoardDocument.Question(100, "P1", "Wisła", null, List.of("Vistula")),
                                new BoardDocument.Question(200, "P2", "Odra", null, null))))),
                new BoardDocument.Round(BoardDocument.RoundType.DOUBLE, List.of(
                        new BoardDocument.Category("Kat2", List.of(
                                new BoardDocument.Question(400, "P3", "Rysy", null, null))))),
                new BoardDocument.Round(BoardDocument.RoundType.FINAL, List.of(
                        new BoardDocument.Category("Fin", List.of(
                                new BoardDocument.Question(0, "PF", "Gagarin", null, null)))))));
    }
}
