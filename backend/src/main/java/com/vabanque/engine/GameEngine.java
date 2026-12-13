package com.vabanque.engine;

import com.vabanque.common.ErrorCode;
import com.vabanque.common.GameException;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.random.RandomGenerator;
import java.util.regex.Pattern;

/**
 * Va Banque game state machine.
 * <p>
 * Pure logic: no I/O, no threads, time is passed in. <b>Not thread-safe</b> — the owning room
 * actor calls it from one thread at a time. Every method validates before mutating, so a thrown
 * {@link GameException} leaves the state untouched. Every visible change bumps {@link #stateVersion()}.
 */
public final class GameEngine {

    public static final int MIN_PLAYERS = 2;
    public static final int MAX_PLAYERS = 4;

    private static final Pattern NICKNAME = Pattern.compile("[\\p{L}\\p{N} _.\\-]{1,20}");
    private static final SecureRandom SECRETS = new SecureRandom();
    private static final Set<GamePhase> BUZZ_PHASES = EnumSet.of(GamePhase.BUZZER_OPEN, GamePhase.BUZZER_ARBITRATION);
    /** Players get the prompt this long before the buzzers unlock (one-way latency + 2σ jitter, clamped). */
    static final double PROMPT_LEAD_MIN_MS = 50;
    static final double PROMPT_LEAD_MAX_MS = 300;
    private static final Comparator<Candidate> BUZZ_ORDER = Comparator
            .comparingDouble(Candidate::rankKey)
            .thenComparingDouble(Candidate::receivedAt)
            .thenComparingLong(Candidate::arrivalSeq);

    private final String roomId;
    private final String hostKey;
    private final GameSettings settings;
    private final ClockLookup clocks;
    private final RandomGenerator random;
    private final List<Round> rounds;
    /** First question of the board's FINAL round, or {@code null} if the board has none. */
    private final Question finalQuestion;
    /** Insertion order = join order. */
    private final Map<String, PlayerState> players = new LinkedHashMap<>();

    private GamePhase phase = GamePhase.LOBBY;
    private long stateVersion;
    private int roundIndex;
    private String chooserId;
    private ActiveQuestion active;
    private FinalRound finalRound;
    private String hostSessionId;
    private String hostUserName;

    /** @param random draws the first chooser */
    public GameEngine(String roomId, String hostKey, BoardDocument board, GameSettings settings, ClockLookup clocks,
                      RandomGenerator random) {
        this.roomId = roomId;
        this.hostKey = hostKey;
        this.settings = settings;
        this.clocks = clocks;
        this.random = random;
        this.rounds = buildRounds(board);
        this.finalQuestion = buildFinalQuestion(board);
    }

    // --- queries ----------------------------------------------------------------------------------

    public String roomId() {
        return roomId;
    }

    public GamePhase phase() {
        return phase;
    }

    public long stateVersion() {
        return stateVersion;
    }

    /** Principal name of the attached host connection, or {@code null}. */
    public String hostUserName() {
        return hostUserName;
    }

    public long connectedPlayerCount() {
        return players.values().stream().filter(p -> p.connected).count();
    }

    public boolean hostAttached() {
        return hostSessionId != null;
    }

    // --- lobby & connections ----------------------------------------------------------------------

    /**
     * JOIN_ROOM. Joining again from the same session is idempotent. A valid {@code rejoinToken}
     * re-attaches an existing player to the new session in any phase (reconnect after refresh).
     */
    public JoinResult join(String sessionId, String rawNickname, String rejoinToken) {
        PlayerState existing = bySession(sessionId);
        if (existing != null) {
            return new JoinResult(existing.id, existing.rejoinToken, false);
        }
        PlayerState returning = rejoinToken == null ? null : byRejoinToken(rejoinToken);
        if (returning != null) {
            returning.sessionId = sessionId;
            returning.connected = true;
            bump();
            return new JoinResult(returning.id, returning.rejoinToken, false);
        }
        if (phase != GamePhase.LOBBY) {
            throw new GameException(ErrorCode.GAME_ALREADY_STARTED, "Gra w tym pokoju już trwa.");
        }
        String nickname = normalizeNickname(rawNickname);
        if (players.size() >= MAX_PLAYERS) {
            throw new GameException(ErrorCode.ROOM_FULL, "Pokój jest pełny (maks. " + MAX_PLAYERS + " graczy).");
        }
        if (isNicknameTaken(nickname)) {
            throw new GameException(ErrorCode.NICK_TAKEN, "Nick \"" + nickname + "\" jest już zajęty.");
        }
        PlayerState player = new PlayerState("p_" + UUID.randomUUID().toString().substring(0, 8),
                nickname, sessionId, newSecret());
        players.put(player.id, player);
        bump();
        return new JoinResult(player.id, player.rejoinToken, true);
    }

    /** HOST_ATTACH: binds the host role to this connection (the latest attach wins). */
    public void attachHost(String providedHostKey, String sessionId, String userName) {
        byte[] expected = hostKey.getBytes(StandardCharsets.UTF_8);
        byte[] provided = providedHostKey == null ? new byte[0] : providedHostKey.getBytes(StandardCharsets.UTF_8);
        if (!MessageDigest.isEqual(expected, provided)) {
            throw new GameException(ErrorCode.NOT_HOST, "Nieprawidłowy klucz gospodarza.");
        }
        hostSessionId = sessionId;
        hostUserName = userName;
    }

    /**
     * Closed WebSocket session. In the lobby the player frees the seat; during a game the seat
     * and score are kept (rejoin with the token) and the player is marked as disconnected.
     */
    public void disconnect(String sessionId) {
        if (sessionId.equals(hostSessionId)) {
            hostSessionId = null;
            hostUserName = null;
        }
        PlayerState player = bySession(sessionId);
        if (player == null) {
            return;
        }
        if (phase == GamePhase.LOBBY) {
            players.remove(player.id);
        } else {
            player.connected = false;
            player.sessionId = null;
        }
        bump();
    }

    // --- host commands ----------------------------------------------------------------------------

    /** START_GAME: from the lobby, with {@value #MIN_PLAYERS}–{@value #MAX_PLAYERS} connected players. The first chooser is drawn at random. */
    public void start(String sessionId, Effects fx) {
        requireHost(sessionId);
        requirePhase(GamePhase.LOBBY);
        List<PlayerState> connected = players.values().stream().filter(p -> p.connected).toList();
        if (connected.size() < MIN_PLAYERS) {
            throw new GameException(ErrorCode.NOT_ENOUGH_PLAYERS,
                    "Do rozpoczęcia gry potrzeba co najmniej " + MIN_PLAYERS + " graczy.");
        }
        roundIndex = 0;
        chooserId = connected.get(random.nextInt(connected.size())).id;
        phase = GamePhase.BOARD;
        bump();
        fx.event(GameEvents.GAME_STARTED, new GameEvents.GameStarted(chooserId));
    }

    /**
     * SELECT_QUESTION by the chooser (the host may pick for them only while they are disconnected).
     * Starts the countdown: the question is shown and the buzzers unlock together at {@code opensAt}.
     * Daily Double questions are played as regular ones for now.
     */
    public void selectQuestion(String sessionId, String questionId, double now, Effects fx) {
        requirePhase(GamePhase.BOARD);
        PlayerState caller = bySession(sessionId);
        boolean isChooser = caller != null && caller.id.equals(chooserId);
        PlayerState chooser = players.get(chooserId);
        boolean hostStandsIn = sessionId.equals(hostSessionId) && (chooser == null || !chooser.connected);
        if (!isChooser && !hostStandsIn) {
            throw new GameException(ErrorCode.NOT_YOUR_TURN, "Pytanie wybiera teraz inny gracz.");
        }
        Round round = currentRound();
        Question question = round.find(questionId);
        if (question == null) {
            throw new GameException(ErrorCode.QUESTION_NOT_FOUND, "Nie ma takiego pytania w tej rundzie.");
        }
        if (round.used.contains(questionId)) {
            throw new GameException(ErrorCode.QUESTION_USED, "To pytanie już było.");
        }
        active = new ActiveQuestion(question);
        fx.event(GameEvents.QUESTION_SELECTED,
                new GameEvents.QuestionSelected(question.id, question.categoryTitle, question.value));
        arm(now, settings.questionCountdownMs(), fx);
    }

    /**
     * SUBMIT_ANSWER, checked automatically. During a question only the answering player may answer;
     * in the final every finalist answers once, in secret.
     */
    public void submitAnswer(String sessionId, String questionId, String text, double now, Effects fx) {
        if (phase == GamePhase.FINAL_ANSWERING) {
            submitFinalAnswer(sessionId, questionId, text);
            return;
        }
        requirePhase(GamePhase.ANSWERING);
        PlayerState player = bySession(sessionId);
        if (player == null || !player.id.equals(active.answeringPlayerId)) {
            throw new GameException(ErrorCode.NOT_YOUR_TURN, "Teraz odpowiada inny gracz.");
        }
        if (!active.question.id.equals(questionId)) {
            throw new GameException(ErrorCode.STALE_COMMAND, "Odpowiedź dotyczy innego pytania.");
        }
        String answer = validAnswer(text);
        Question q = active.question;
        judge(player, answer, AnswerMatcher.matches(answer, q.answer, q.alternatives), now, fx);
    }

    private static String validAnswer(String text) {
        String answer = text == null ? "" : text.strip();
        if (answer.isEmpty() || answer.length() > AnswerMatcher.MAX_ANSWER_LENGTH) {
            throw new GameException(ErrorCode.BAD_REQUEST,
                    "Odpowiedź musi mieć od 1 do " + AnswerMatcher.MAX_ANSWER_LENGTH + " znaków.");
        }
        return answer;
    }

    /**
     * ANSWER_RESULT: manual judgement by the host (e.g. a player who cannot type), before the
     * player submits an answer.
     */
    public void answerResult(String sessionId, String questionId, String playerId, boolean correct,
                             double now, Effects fx) {
        requireHost(sessionId);
        requirePhase(GamePhase.ANSWERING);
        if (!active.question.id.equals(questionId) || !active.answeringPlayerId.equals(playerId)) {
            throw new GameException(ErrorCode.STALE_COMMAND, "Ocena dotyczy innego zgłoszenia.");
        }
        judge(players.get(playerId), null, correct, now, fx);
    }

    /**
     * Correct: +value, the player chooses next. Wrong: −value and the buzzers reopen for the players
     * who have not tried yet. Without a correct answer the chooser stays.
     */
    private void judge(PlayerState player, String text, boolean correct, double now, Effects fx) {
        String questionId = active.question.id;
        int delta = correct ? active.question.value : -active.question.value;
        player.score += delta;
        active.attempts.add(new RoomSnapshot.AnswerAttempt(player.id, text, correct));
        fx.event(GameEvents.ANSWER_RESULT,
                new GameEvents.AnswerResult(questionId, player.id, text, correct, delta, player.score));
        String playerId = player.id;
        if (correct) {
            chooserId = playerId;
            closeQuestion(fx);
            active = null;
            phase = currentRound().exhausted() ? GamePhase.ROUND_END : GamePhase.BOARD;
            bump();
        } else {
            active.answeringPlayerId = null;
            arm(now, 0, fx);
        }
    }

    /** REVEAL_ANSWER: the host skips the question before anybody answers. */
    public void reveal(String sessionId, Effects fx) {
        requireHost(sessionId);
        if (!BUZZ_PHASES.contains(phase)) {
            throw invalidPhase();
        }
        toReveal(fx);
    }

    /**
     * CONTINUE: from the revealed answer back to the board; from the end of a round to the next one
     * (the chooser carries over) or to the final; in the final reveal, to the next finalist.
     */
    public void continueGame(String sessionId, double now, Effects fx) {
        requireHost(sessionId);
        switch (phase) {
            case QUESTION_REVEAL -> {
                active = null;
                phase = currentRound().exhausted() ? GamePhase.ROUND_END : GamePhase.BOARD;
            }
            case ROUND_END -> {
                if (roundIndex + 1 < rounds.size()) {
                    roundIndex++;
                    phase = GamePhase.BOARD;
                    fx.event(GameEvents.ROUND_STARTED,
                            new GameEvents.RoundStarted(roundIndex, currentRound().type, chooserId));
                } else if (!startFinal(now, fx)) {
                    gameOver(fx);
                }
            }
            case FINAL_REVEAL -> {
                if (!revealNextFinalist(fx)) {
                    gameOver(fx);
                }
            }
            default -> throw invalidPhase();
        }
        bump();
    }

    private void gameOver(Effects fx) {
        phase = GamePhase.GAME_OVER;
        fx.event(GameEvents.GAME_OVER, new GameEvents.GameOver(standings()));
    }

    // --- final ------------------------------------------------------------------------------------

    /**
     * Starts the final with every player whose score is positive, in reveal order (lowest score
     * first, ties by join order). Only the category is shown while wagers are placed.
     *
     * @return {@code false} if there is no final question or no finalist
     */
    private boolean startFinal(double now, Effects fx) {
        if (finalQuestion == null) {
            return false;
        }
        List<PlayerState> finalists = players.values().stream()
                .filter(p -> p.score > 0)
                .sorted(Comparator.comparingInt(p -> p.score))
                .toList();
        if (finalists.isEmpty()) {
            return false;
        }
        finalRound = new FinalRound();
        for (PlayerState p : finalists) {
            finalRound.entries.put(p.id, new FinalEntry(p.id));
        }
        finalRound.deadline = now + settings.finalWagerTimeoutMs();
        phase = GamePhase.FINAL_WAGER;
        fx.event(GameEvents.FINAL_STARTED, new GameEvents.FinalStarted(finalQuestion.categoryTitle,
                List.copyOf(finalRound.entries.keySet())));
        fx.schedule(finalRound.deadline, new TimerKey(TimerKey.Kind.FINAL_WAGER_TIMEOUT, finalQuestion.id, 0));
        return true;
    }

    /** SUBMIT_WAGER: a finalist bets 0 … current score, once and in secret. */
    public void submitWager(String sessionId, int amount, double now, Effects fx) {
        requirePhase(GamePhase.FINAL_WAGER);
        FinalEntry entry = finalEntryOf(sessionId);
        if (entry.wager != null) {
            throw new GameException(ErrorCode.ALREADY_SUBMITTED, "Zakład został już przyjęty.");
        }
        int score = players.get(entry.playerId).score;
        if (amount < 0 || amount > score) {
            throw new GameException(ErrorCode.INVALID_WAGER, "Zakład musi wynosić od 0 do " + score + ".");
        }
        entry.wager = amount;
        bump();
        if (finalRound.entries.values().stream().allMatch(e -> e.wager != null)) {
            startFinalAnswering(now, fx);
        }
    }

    /** Missing wagers count as 0; the question is shown and the answer time starts. */
    private void startFinalAnswering(double now, Effects fx) {
        for (FinalEntry e : finalRound.entries.values()) {
            if (e.wager == null) {
                e.wager = 0;
            }
        }
        finalRound.deadline = now + settings.finalAnswerTimeoutMs();
        phase = GamePhase.FINAL_ANSWERING;
        bump();
        fx.schedule(finalRound.deadline, new TimerKey(TimerKey.Kind.FINAL_ANSWER_TIMEOUT, finalQuestion.id, 0));
    }

    private void submitFinalAnswer(String sessionId, String questionId, String text) {
        FinalEntry entry = finalEntryOf(sessionId);
        if (!finalQuestion.id.equals(questionId)) {
            throw new GameException(ErrorCode.STALE_COMMAND, "Odpowiedź dotyczy innego pytania.");
        }
        if (entry.answer != null) {
            throw new GameException(ErrorCode.ALREADY_SUBMITTED, "Odpowiedź została już wysłana.");
        }
        entry.answer = validAnswer(text);
        entry.correct = AnswerMatcher.matches(entry.answer, finalQuestion.answer, finalQuestion.alternatives);
        bump();
        if (finalRound.entries.values().stream().allMatch(e -> e.answer != null)) {
            startFinalReveal();
        }
    }

    private void startFinalReveal() {
        finalRound.deadline = Double.NaN;
        phase = GamePhase.FINAL_REVEAL;
        bump();
    }

    /** Reveals the next finalist and applies ±wager. @return {@code false} if everybody is revealed */
    private boolean revealNextFinalist(Effects fx) {
        for (FinalEntry e : finalRound.entries.values()) {
            if (!e.revealed) {
                e.revealed = true;
                PlayerState player = players.get(e.playerId);
                player.score += e.correct ? e.wager : -e.wager;
                fx.event(GameEvents.FINAL_REVEALED,
                        new GameEvents.FinalRevealed(e.playerId, e.answer, e.correct, e.wager, player.score));
                return true;
            }
        }
        return false;
    }

    private FinalEntry finalEntryOf(String sessionId) {
        PlayerState player = bySession(sessionId);
        FinalEntry entry = player == null ? null : finalRound.entries.get(player.id);
        if (entry == null) {
            throw new GameException(ErrorCode.NOT_ELIGIBLE,
                    "W finale grają tylko gracze z dodatnim wynikiem.");
        }
        return entry;
    }

    // --- buzzer -----------------------------------------------------------------------------------

    /**
     * BUZZ_IN: a player pressed the buzzer.
     *
     * @param clientPressTs raw client clock at press time
     * @param receivedAt    server receive time (taken in the inbound interceptor)
     */
    public void buzz(String sessionId, String questionId, int armId, double clientPressTs, double receivedAt,
                     Effects fx) {
        PlayerState player = bySession(sessionId);
        if (player == null) {
            throw new GameException(ErrorCode.NOT_A_PLAYER, "To połączenie nie jest graczem w tym pokoju.");
        }
        if (active == null || !active.question.id.equals(questionId) || !BUZZ_PHASES.contains(phase)) {
            throw new GameException(ErrorCode.INVALID_PHASE, "Zgłoszenie nie jest teraz możliwe.");
        }
        if (active.attempted.contains(player.id)) {
            throw new GameException(ErrorCode.ALREADY_ATTEMPTED, "Już odpowiadałeś na to pytanie.");
        }
        if (player.lockedUntil > receivedAt) {
            throw new GameException(ErrorCode.LOCKED_OUT, "Przycisk jest zablokowany po falstarcie.");
        }
        if (armId != active.armId) {
            throw new GameException(ErrorCode.STALE_COMMAND, "Zgłoszenie dotyczy poprzedniego otwarcia przycisków.");
        }
        if (!active.eligible.contains(player.id)) {
            throw new GameException(ErrorCode.NOT_ELIGIBLE, "Nie bierzesz udziału w tym otwarciu przycisków.");
        }
        if (active.buzzedInArm.contains(player.id)) {
            throw new GameException(ErrorCode.DUPLICATE_BUZZ, "Zgłoszenie już zostało przyjęte.");
        }

        ClockProfile profile = clocks.profile(sessionId);
        double maxComp = maxCompensation(profile);
        double estimatedPress = clientPressTs + profile.offsetMs();
        double effective = Math.clamp(estimatedPress, receivedAt - maxComp, receivedAt);

        if (receivedAt < active.opensAt || effective < active.opensAt - settings.falseStartToleranceMs()) {
            falseStart(player, receivedAt, fx);
            return;
        }

        double reactionMs = Math.max(0, effective - active.opensAt);
        double rankKey = Math.max(effective, active.opensAt + settings.minReactionMs());
        active.candidates.add(new Candidate(player.id, rankKey, receivedAt, ++active.arrivalSeq, reactionMs));
        active.buzzedInArm.add(player.id);

        if (phase == GamePhase.BUZZER_OPEN) {
            phase = GamePhase.BUZZER_ARBITRATION;
            bump();
            double window = Math.clamp(maxCompensationOfWaitingPlayers() + 10,
                    settings.windowMinMs(), settings.windowMaxMs());
            fx.schedule(receivedAt + window,
                    new TimerKey(TimerKey.Kind.ARBITRATION_CLOSE, questionId, active.armId));
        }
        if (allUnlockedEligibleBuzzed(receivedAt)) {
            closeArbitration(receivedAt, fx);
        }
    }

    /** Scheduled timer fired. Stale timers (other question / buzzer opening / phase) are ignored. */
    public void onTimer(TimerKey key, double now, Effects fx) {
        switch (key.kind()) {
            case FINAL_WAGER_TIMEOUT -> {
                if (phase == GamePhase.FINAL_WAGER) {
                    startFinalAnswering(now, fx);
                }
                return;
            }
            case FINAL_ANSWER_TIMEOUT -> {
                if (phase == GamePhase.FINAL_ANSWERING) {
                    startFinalReveal();
                }
                return;
            }
            default -> {
            }
        }
        if (active == null || !active.question.id.equals(key.questionId()) || active.armId != key.armId()) {
            return;
        }
        switch (key.kind()) {
            case PROMPT_RELEASE -> {
                if (!active.promptSent) {
                    active.promptSent = true;
                    bump();
                }
            }
            case BUZZER_TIMEOUT -> {
                if (phase == GamePhase.BUZZER_OPEN) {
                    toReveal(fx);
                }
            }
            case ARBITRATION_CLOSE -> {
                if (phase == GamePhase.BUZZER_ARBITRATION) {
                    closeArbitration(now, fx);
                }
            }
            case ANSWER_TIMEOUT -> {
                if (phase == GamePhase.ANSWERING) {
                    judge(players.get(active.answeringPlayerId), null, false, now, fx);
                }
            }
        }
    }

    /**
     * Schedules the buzzer unlock. The lead covers the slowest eligible player's latency and is at
     * least {@code minLeadMs} (the question countdown after a pick, 0 when re-opening).
     */
    private void arm(double now, double minLeadMs, Effects fx) {
        List<PlayerState> eligible = players.values().stream()
                .filter(p -> p.connected && !active.attempted.contains(p.id))
                .toList();
        if (eligible.isEmpty()) {
            toReveal(fx);
            return;
        }
        double maxRtt = 0;
        double maxJitter = 0;
        for (PlayerState p : eligible) {
            ClockProfile profile = clocks.profile(p.sessionId);
            maxRtt = Math.max(maxRtt, profile.rttMs());
            maxJitter = Math.max(maxJitter, profile.jitterMs());
        }
        double latencyLead = Math.clamp(maxRtt + 2 * maxJitter + 50, settings.leadMinMs(), settings.leadMaxMs());
        double lead = Math.max(minLeadMs, latencyLead);

        active.armId++;
        active.opensAt = now + lead;
        active.closesAt = active.opensAt + settings.buzzerTimeoutMs();
        active.eligible = eligible.stream().map(p -> p.id).collect(LinkedHashSet::new, Set::add, Set::addAll);
        active.candidates.clear();
        active.buzzedInArm.clear();
        active.answerDeadline = Double.NaN;
        phase = GamePhase.BUZZER_OPEN;
        bump();
        fx.event(GameEvents.BUZZERS_ARMED, new GameEvents.BuzzersArmed(active.question.id, active.armId,
                active.opensAt, active.closesAt, List.copyOf(active.eligible)));
        fx.schedule(active.closesAt, new TimerKey(TimerKey.Kind.BUZZER_TIMEOUT, active.question.id, active.armId));
        if (!active.promptSent) {
            // Players get the prompt just before the unlock: early enough to arrive in time over their
            // connection (the UI shows it at opensAt), too late to give a modified client a head start.
            double promptLead = Math.clamp(maxRtt / 2 + 2 * maxJitter + 50, PROMPT_LEAD_MIN_MS, PROMPT_LEAD_MAX_MS);
            fx.schedule(Math.max(now, active.opensAt - promptLead),
                    new TimerKey(TimerKey.Kind.PROMPT_RELEASE, active.question.id, active.armId));
        }
    }

    private void falseStart(PlayerState player, double receivedAt, Effects fx) {
        player.lockedUntil = receivedAt + settings.falseStartLockoutMs();
        bump();
        fx.event(GameEvents.FALSE_START, new GameEvents.FalseStart(player.id, player.lockedUntil));
    }

    private void closeArbitration(double now, Effects fx) {
        List<Candidate> ranked = active.candidates.stream().sorted(BUZZ_ORDER).toList();
        Candidate winner = ranked.getFirst();
        active.ranking = ranked.stream().map(c -> new RoomSnapshot.BuzzResult(c.playerId, c.reactionMs)).toList();
        active.answeringPlayerId = winner.playerId;
        active.attempted.add(winner.playerId);
        active.answerDeadline = now + settings.answerTimeoutMs();
        phase = GamePhase.ANSWERING;
        bump();
        fx.event(GameEvents.BUZZ_WINNER, new GameEvents.BuzzWinner(active.question.id, active.armId,
                winner.playerId, winner.reactionMs, active.ranking));
        fx.schedule(active.answerDeadline, new TimerKey(TimerKey.Kind.ANSWER_TIMEOUT, active.question.id, active.armId));
    }

    private void toReveal(Effects fx) {
        closeQuestion(fx);
        phase = GamePhase.QUESTION_REVEAL;
        bump();
    }

    private void closeQuestion(Effects fx) {
        active.revealed = true;
        currentRound().used.add(active.question.id);
        fx.event(GameEvents.QUESTION_CLOSED, new GameEvents.QuestionClosed(active.question.id, active.question.answer));
    }

    /** Latency compensation budget of a connection: one-way delay + 2σ jitter, capped. */
    private double maxCompensation(ClockProfile profile) {
        return Math.min(settings.maxCompensationMs(), profile.rttMs() / 2 + 2 * profile.jitterMs() + 5);
    }

    /**
     * A slower player who pressed earlier can arrive later by at most their own compensation budget,
     * so the arbitration window has to cover the largest budget among players who have not buzzed yet.
     */
    private double maxCompensationOfWaitingPlayers() {
        double max = 0;
        for (String id : active.eligible) {
            if (!active.buzzedInArm.contains(id)) {
                max = Math.max(max, maxCompensation(clocks.profile(players.get(id).sessionId)));
            }
        }
        return max;
    }

    private boolean allUnlockedEligibleBuzzed(double now) {
        for (String id : active.eligible) {
            PlayerState p = players.get(id);
            if (p.connected && p.lockedUntil <= now && !active.buzzedInArm.contains(id)) {
                return false;
            }
        }
        return true;
    }

    // --- projections ------------------------------------------------------------------------------

    public RoomSnapshot snapshot(boolean forHost) {
        List<RoomSnapshot.Participant> participants = players.values().stream()
                .map(GameEngine::toParticipant)
                .toList();
        RoomSnapshot.RoundView round = phase == GamePhase.LOBBY ? null : roundView();
        RoomSnapshot.QuestionView question = active == null ? null : questionView(forHost);
        Map<String, ClockProfile> playerClocks = null;
        if (forHost) {
            playerClocks = new LinkedHashMap<>();
            for (PlayerState p : players.values()) {
                playerClocks.put(p.id, p.sessionId == null ? ClockProfile.NONE : clocks.profile(p.sessionId));
            }
        }
        return new RoomSnapshot(roomId, phase, stateVersion, MAX_PLAYERS, participants, chooserId, round,
                question, finalQuestion != null, finalRound == null ? null : finalView(forHost), playerClocks);
    }

    /** Wagers and answers stay secret until revealed; the prompt is withheld while wagers are placed. */
    private RoomSnapshot.FinalView finalView(boolean forHost) {
        boolean revealing = phase == GamePhase.FINAL_REVEAL || phase == GamePhase.GAME_OVER;
        List<RoomSnapshot.FinalEntryView> entries = finalRound.entries.values().stream()
                .map(e -> e.revealed
                        ? new RoomSnapshot.FinalEntryView(e.playerId, true, e.answer != null, true, e.wager,
                                e.answer, e.correct, e.correct ? e.wager : -e.wager)
                        : new RoomSnapshot.FinalEntryView(e.playerId, e.wager != null, e.answer != null, false,
                                null, null, null, null))
                .toList();
        return new RoomSnapshot.FinalView(finalQuestion.categoryTitle,
                phase == GamePhase.FINAL_WAGER ? null : finalQuestion.prompt,
                nullable(finalRound.deadline),
                forHost || revealing ? finalQuestion.answer : null,
                entries);
    }

    private RoomSnapshot.RoundView roundView() {
        Round round = currentRound();
        List<RoomSnapshot.CategoryView> categories = round.categories.stream()
                .map(c -> new RoomSnapshot.CategoryView(c.title, c.questions.stream()
                        .map(q -> new RoomSnapshot.CellView(q.id, q.value, round.used.contains(q.id)))
                        .toList()))
                .toList();
        return new RoomSnapshot.RoundView(roundIndex, rounds.size(), round.type, categories);
    }

    private RoomSnapshot.QuestionView questionView(boolean forHost) {
        Question q = active.question;
        boolean showPrompt = forHost || active.promptSent || active.revealed;
        return new RoomSnapshot.QuestionView(q.id, q.categoryTitle, q.value, showPrompt ? q.prompt : null,
                showPrompt ? q.mediaUrl : null, active.armId,
                nullable(active.opensAt), nullable(active.closesAt), List.copyOf(active.eligible),
                List.copyOf(active.attempted), active.answeringPlayerId, nullable(active.answerDeadline),
                active.ranking, List.copyOf(active.attempts), forHost || active.revealed ? q.answer : null);
    }

    private static RoomSnapshot.Participant toParticipant(PlayerState p) {
        return new RoomSnapshot.Participant(p.id, p.nickname, p.score, p.connected,
                p.lockedUntil > 0 ? p.lockedUntil : null);
    }

    private List<RoomSnapshot.Participant> standings() {
        return players.values().stream()
                .sorted(Comparator.comparingInt((PlayerState p) -> p.score).reversed())
                .map(GameEngine::toParticipant)
                .toList();
    }

    private static Double nullable(double value) {
        return Double.isNaN(value) ? null : value;
    }

    // --- helpers ----------------------------------------------------------------------------------

    private void requireHost(String sessionId) {
        if (hostSessionId == null || !hostSessionId.equals(sessionId)) {
            throw new GameException(ErrorCode.NOT_HOST, "Tę akcję może wykonać tylko gospodarz.");
        }
    }

    private void requirePhase(GamePhase expected) {
        if (phase != expected) {
            throw invalidPhase();
        }
    }

    private GameException invalidPhase() {
        return new GameException(ErrorCode.INVALID_PHASE, "Ta akcja nie jest możliwa w fazie " + phase + ".");
    }

    private void bump() {
        stateVersion++;
    }

    private Round currentRound() {
        return rounds.get(roundIndex);
    }

    private PlayerState bySession(String sessionId) {
        for (PlayerState p : players.values()) {
            if (sessionId.equals(p.sessionId)) {
                return p;
            }
        }
        return null;
    }

    private PlayerState byRejoinToken(String token) {
        byte[] provided = token.getBytes(StandardCharsets.UTF_8);
        for (PlayerState p : players.values()) {
            if (MessageDigest.isEqual(p.rejoinToken.getBytes(StandardCharsets.UTF_8), provided)) {
                return p;
            }
        }
        return null;
    }

    private boolean isNicknameTaken(String nickname) {
        String key = nickname.toLowerCase(Locale.ROOT);
        return players.values().stream().anyMatch(p -> p.nickname.toLowerCase(Locale.ROOT).equals(key));
    }

    private static String normalizeNickname(String raw) {
        String nickname = raw == null ? "" : raw.strip().replaceAll("\\s+", " ");
        if (!NICKNAME.matcher(nickname).matches()) {
            throw new GameException(ErrorCode.INVALID_NICKNAME,
                    "Nick musi mieć 1–20 znaków (litery, cyfry, spacja, _ . -).");
        }
        return nickname;
    }

    private static String newSecret() {
        byte[] bytes = new byte[18];
        SECRETS.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    /** Regular rounds (without FINAL); question ids are stable: q-{round}-{category}-{row}. */
    private static List<Round> buildRounds(BoardDocument board) {
        List<Round> result = new ArrayList<>();
        for (BoardDocument.Round docRound : board.rounds()) {
            if (docRound.type() == BoardDocument.RoundType.FINAL || docRound.categories().isEmpty()) {
                continue;
            }
            int r = result.size();
            List<Category> categories = new ArrayList<>();
            for (int c = 0; c < docRound.categories().size(); c++) {
                BoardDocument.Category docCategory = docRound.categories().get(c);
                List<Question> questions = new ArrayList<>();
                for (int q = 0; q < docCategory.questions().size(); q++) {
                    BoardDocument.Question d = docCategory.questions().get(q);
                    questions.add(new Question("q-%d-%d-%d".formatted(r, c, q), docCategory.title(), d.value(),
                            d.prompt(), d.answer(), d.alternatives(), d.mediaUrl()));
                }
                categories.add(new Category(docCategory.title(), questions));
            }
            result.add(new Round(docRound.type(), categories));
        }
        if (result.isEmpty()) {
            throw new IllegalArgumentException("Board has no playable rounds");
        }
        return result;
    }

    /** First question of the first category of the FINAL round, if the board has one. */
    private static Question buildFinalQuestion(BoardDocument board) {
        for (BoardDocument.Round docRound : board.rounds()) {
            if (docRound.type() == BoardDocument.RoundType.FINAL) {
                for (BoardDocument.Category c : docRound.categories()) {
                    if (!c.questions().isEmpty()) {
                        BoardDocument.Question d = c.questions().getFirst();
                        return new Question("final", c.title(), 0, d.prompt(), d.answer(), d.alternatives(),
                                d.mediaUrl());
                    }
                }
            }
        }
        return null;
    }

    // --- state ------------------------------------------------------------------------------------

    private static final class FinalRound {
        /** Reveal order: lowest score before the final first. */
        final Map<String, FinalEntry> entries = new LinkedHashMap<>();
        double deadline = Double.NaN;
    }

    private static final class FinalEntry {
        final String playerId;
        Integer wager;
        String answer;
        boolean correct;
        boolean revealed;

        FinalEntry(String playerId) {
            this.playerId = playerId;
        }
    }

    public record JoinResult(String playerId, String rejoinToken, boolean newlyJoined) {
    }

    private static final class PlayerState {
        final String id;
        final String nickname;
        final String rejoinToken;
        String sessionId;
        int score;
        boolean connected = true;
        double lockedUntil;

        PlayerState(String id, String nickname, String sessionId, String rejoinToken) {
            this.id = id;
            this.nickname = nickname;
            this.sessionId = sessionId;
            this.rejoinToken = rejoinToken;
        }
    }

    private record Question(String id, String categoryTitle, int value, String prompt, String answer,
                            List<String> alternatives, String mediaUrl) {
    }

    private record Category(String title, List<Question> questions) {
    }

    private static final class Round {
        final BoardDocument.RoundType type;
        final List<Category> categories;
        final Set<String> used = new HashSet<>();

        Round(BoardDocument.RoundType type, List<Category> categories) {
            this.type = type;
            this.categories = categories;
        }

        Question find(String questionId) {
            for (Category c : categories) {
                for (Question q : c.questions) {
                    if (q.id.equals(questionId)) {
                        return q;
                    }
                }
            }
            return null;
        }

        boolean exhausted() {
            return categories.stream().mapToInt(c -> c.questions.size()).sum() == used.size();
        }
    }

    /**
     * @param rankKey    effective press time with the human floor applied (sort key)
     * @param reactionMs effective press time minus opensAt (shown to players)
     */
    private record Candidate(String playerId, double rankKey, double receivedAt, long arrivalSeq,
                             double reactionMs) {
    }

    private static final class ActiveQuestion {
        final Question question;
        final Set<String> attempted = new LinkedHashSet<>();
        final List<Candidate> candidates = new ArrayList<>();
        final Set<String> buzzedInArm = new HashSet<>();
        Set<String> eligible = Set.of();
        int armId;
        long arrivalSeq;
        double opensAt = Double.NaN;
        double closesAt = Double.NaN;
        double answerDeadline = Double.NaN;
        String answeringPlayerId;
        List<RoomSnapshot.BuzzResult> ranking = List.of();
        final List<RoomSnapshot.AnswerAttempt> attempts = new ArrayList<>();
        boolean revealed;
        /** Whether players get the prompt (withheld during the countdown, so it cannot be read early). */
        boolean promptSent;

        ActiveQuestion(Question question) {
            this.question = question;
        }
    }
}
