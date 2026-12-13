package com.vabanque.auth;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.vabanque.board.BoardService;
import com.vabanque.engine.BoardDocument;
import com.vabanque.library.CategoryDocument;
import com.vabanque.library.CategoryLibraryService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.sql.Timestamp;
import java.time.Clock;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * The sample boards (and their categories in the library) belong to one account, by default "Bajczel"
 * ({@code vabanque.samples.owner}). Everyone sees them, because boards and categories are shared.
 * <p>
 * They are installed when that account exists: at startup, or right after it registers. Each item is
 * installed once (recorded in {@code sample_content}), so a deleted sample does not come back. An item the
 * owner already has under the same title (e.g. imported by hand) is not added again. Unchanged copies
 * of the samples in other accounts (from the time every new account got its own copy) are removed once.
 */
@Component
public class SampleContent {

    private static final Logger log = LoggerFactory.getLogger(SampleContent.class);
    static final List<String> SAMPLE_BOARDS =
            List.of("boards/sample.json", "boards/sample-2.json", "boards/sample-3.json");

    private final String ownerName;
    private final AppUserRepository users;
    private final BoardService boards;
    private final CategoryLibraryService library;
    private final ObjectMapper objectMapper;
    private final JdbcTemplate jdbc;
    private final TransactionTemplate transaction;
    private final Clock clock;

    public SampleContent(@Value("${vabanque.samples.owner:Bajczel}") String ownerName, AppUserRepository users,
                         BoardService boards, CategoryLibraryService library, ObjectMapper objectMapper,
                         JdbcTemplate jdbc, TransactionTemplate transaction, Clock clock) {
        this.ownerName = ownerName == null ? "" : ownerName.strip();
        this.users = users;
        this.boards = boards;
        this.library = library;
        this.objectMapper = objectMapper;
        this.jdbc = jdbc;
        this.transaction = transaction;
        this.clock = clock;
    }

    @EventListener(ApplicationReadyEvent.class)
    public void installAtStartup() {
        if (ownerName.isEmpty()) {
            return;
        }
        try {
            users.findByUsernameKey(AppUser.key(ownerName))
                    .ifPresent(owner -> transaction.executeWithoutResult(status -> install(owner.getId())));
        } catch (RuntimeException e) {
            // The game must start even if the samples cannot be installed (it is retried at the next start).
            log.error("Could not install the sample boards for {}", ownerName, e);
        }
    }

    /** Called in the registration transaction: installs the samples if the new account is their owner. */
    void installIfOwner(AppUser user) {
        if (!ownerName.isEmpty() && AppUser.key(user.getUsername()).equals(AppUser.key(ownerName))) {
            install(user.getId());
        }
    }

    private void install(UUID ownerId) {
        int boardsAdded = 0;
        int categoriesAdded = 0;
        int copiesRemoved = 0;
        for (String path : SAMPLE_BOARDS) {
            BoardDocument board = read(path);
            if (once("board:" + path) && !boards.hasTitle(ownerId, board.title())) {
                boards.create(ownerId, board);
                boardsAdded++;
            }
            List<CategoryDocument> categories = categories(board);
            for (CategoryDocument category : categories) {
                if (once("category:" + path + ":" + category.title()) && !library.hasTitle(ownerId, category.title())) {
                    library.create(ownerId, category);
                    categoriesAdded++;
                }
            }
            if (once("copies:" + path)) {
                copiesRemoved += boards.deleteCopies(board, ownerId);
                for (CategoryDocument category : categories) {
                    copiesRemoved += library.deleteCopies(category, ownerId);
                }
            }
        }
        if (boardsAdded + categoriesAdded + copiesRemoved > 0) {
            log.info("Samples of {}: added {} boards and {} categories, removed {} unchanged copies of other hosts",
                    ownerName, boardsAdded, categoriesAdded, copiesRemoved);
        }
    }

    /** True the first time for {@code name} (and records it), false afterwards. */
    private boolean once(String name) {
        Integer done = jdbc.queryForObject("select count(*) from sample_content where name = ?", Integer.class, name);
        if (done != null && done > 0) {
            return false;
        }
        jdbc.update("insert into sample_content (name, done_at) values (?, ?)", name, Timestamp.from(clock.instant()));
        return true;
    }

    /** The board's categories (without the final) as library categories. */
    private static List<CategoryDocument> categories(BoardDocument board) {
        String description = "Z planszy „" + board.title() + "”";
        List<CategoryDocument> result = new ArrayList<>();
        for (BoardDocument.Round round : board.rounds()) {
            if (round.type() == BoardDocument.RoundType.FINAL) {
                continue;
            }
            for (BoardDocument.Category category : round.categories()) {
                result.add(new CategoryDocument(category.title(), description, category.questions().stream()
                        .map(q -> new CategoryDocument.Question(q.prompt(), q.answer(), q.mediaUrl(), q.alternatives()))
                        .toList()));
            }
        }
        return result;
    }

    private BoardDocument read(String path) {
        try (InputStream in = new ClassPathResource(path).getInputStream()) {
            return objectMapper.readValue(in, BoardDocument.class);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
