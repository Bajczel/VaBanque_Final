package com.vabanque.board;

import com.vabanque.auth.UserNames;
import com.vabanque.common.ErrorCode;
import com.vabanque.common.GameException;
import com.vabanque.engine.BoardDocument;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

/**
 * Boards from the board editor: list, read, create (also import), update with conflict detection, delete.
 * Every host sees all boards (and can start a game with any of them), but only the owner
 * ({@code viewerId} equal to the board's owner) may change or delete a board.
 */
@Service
@Transactional
public class BoardService {

    private final BoardRepository boards;
    private final UserNames userNames;
    private final Clock clock;

    public BoardService(BoardRepository boards, UserNames userNames, Clock clock) {
        this.boards = boards;
        this.userNames = userNames;
        this.clock = clock;
    }

    /** All boards, newest first; the viewer's own ones are marked with {@code mine}. */
    @Transactional(readOnly = true)
    public List<BoardSummary> list(UUID viewerId) {
        List<Board> all = boards.findAllByOrderByUpdatedAtDesc();
        Map<UUID, String> names = userNames.of(all.stream().map(Board::getOwnerId).toList());
        return all.stream().map(b -> summary(b, viewerId, names.get(b.getOwnerId()))).toList();
    }

    @Transactional(readOnly = true)
    public BoardDetails get(UUID viewerId, UUID id) {
        return details(require(id), viewerId);
    }

    /** The board's content for a new game (a copy: later edits do not affect a running game). */
    @Transactional(readOnly = true)
    public BoardDocument document(UUID id) {
        return BoardMapper.toDocument(require(id));
    }

    public BoardDetails create(UUID ownerId, BoardDocument document) {
        BoardDocument valid = BoardValidator.normalize(document);
        Board board = new Board(ownerId, clock.instant());
        BoardMapper.fill(board, valid);
        return details(boards.saveAndFlush(board), ownerId);
    }

    /**
     * Replaces the board's content. {@code expectedVersion} is the version the editor loaded; if the
     * board was saved in the meantime (e.g. another window), the update is rejected with CONFLICT.
     */
    public BoardDetails update(UUID ownerId, UUID id, long expectedVersion, BoardDocument document) {
        BoardDocument valid = BoardValidator.normalize(document);
        Board board = requireOwn(ownerId, id);
        if (board.getVersion() != expectedVersion) {
            throw conflict();
        }
        board.getCategories().clear();
        // Delete the old rows first: otherwise the new ones would hit the (board, round, position) unique keys.
        boards.flush();
        BoardMapper.fill(board, valid);
        board.setUpdatedAt(clock.instant());
        return details(boards.saveAndFlush(board), ownerId);
    }

    public void delete(UUID ownerId, UUID id) {
        boards.delete(requireOwn(ownerId, id));
    }

    /** Whether the owner has a board with exactly this title. */
    @Transactional(readOnly = true)
    public boolean hasTitle(UUID ownerId, String title) {
        return boards.existsByOwnerIdAndTitle(ownerId, title);
    }

    /**
     * Deletes other hosts' unchanged copies of {@code original} (same content after validation).
     * Copies someone has edited stay.
     */
    public int deleteCopies(BoardDocument original, UUID keepOwnerId) {
        BoardDocument expected = BoardValidator.normalize(original);
        List<Board> copies = boards.findAllByTitle(expected.title()).stream()
                .filter(b -> !Objects.equals(b.getOwnerId(), keepOwnerId))
                .filter(b -> BoardMapper.toDocument(b).equals(expected))
                .toList();
        boards.deleteAll(copies);
        return copies.size();
    }

    /** Boards from before host accounts go to the first registered host. */
    public int adoptOwnerless(UUID ownerId) {
        return boards.adoptOwnerless(ownerId);
    }

    static GameException conflict() {
        return new GameException(ErrorCode.CONFLICT,
                "Tablica została w międzyczasie zmieniona (np. w innym oknie). Wczytaj ją ponownie.");
    }

    private Board require(UUID id) {
        return boards.findById(id).orElseThrow(() ->
                new GameException(ErrorCode.BOARD_NOT_FOUND, "Nie ma takiej tablicy."));
    }

    private Board requireOwn(UUID ownerId, UUID id) {
        Board board = require(id);
        if (!Objects.equals(board.getOwnerId(), ownerId)) {
            throw new GameException(ErrorCode.NOT_OWNER,
                    "To tablica innego hosta. Możesz ją przeglądać i zrobić kopię, ale edytować może tylko jej autor.");
        }
        return board;
    }

    private BoardDetails details(Board board, UUID viewerId) {
        return new BoardDetails(board.getId(), board.getVersion(), board.getUpdatedAt(),
                userNames.of(board.getOwnerId()), Objects.equals(board.getOwnerId(), viewerId),
                BoardMapper.toDocument(board));
    }

    private static BoardSummary summary(Board board, UUID viewerId, String ownerName) {
        BoardDocument doc = BoardMapper.toDocument(board);
        int categories = 0;
        int questions = 0;
        boolean hasFinal = false;
        for (BoardDocument.Round round : doc.rounds()) {
            if (round.type() == BoardDocument.RoundType.FINAL) {
                hasFinal = true;
                continue;
            }
            categories += round.categories().size();
            questions += round.categories().stream().mapToInt(c -> c.questions().size()).sum();
        }
        int regularRounds = (int) doc.rounds().stream().filter(r -> r.type() != BoardDocument.RoundType.FINAL).count();
        return new BoardSummary(board.getId(), board.getTitle(), board.getDescription(), regularRounds, categories,
                questions, hasFinal, board.getUpdatedAt(), ownerName, Objects.equals(board.getOwnerId(), viewerId));
    }

    /**
     * @param ownerName the owner's username (null for a board from before host accounts)
     * @param mine      whether the viewer owns the board (and may edit or delete it)
     */
    public record BoardSummary(UUID id, String title, String description, int rounds, int categories, int questions,
                               boolean hasFinal, Instant updatedAt, String ownerName, boolean mine) {
    }

    /** @param version pass it back with the next update (optimistic locking) */
    public record BoardDetails(UUID id, long version, Instant updatedAt, String ownerName, boolean mine,
                               BoardDocument board) {
    }
}
