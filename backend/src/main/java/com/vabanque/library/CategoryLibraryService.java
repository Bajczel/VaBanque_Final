package com.vabanque.library;

import com.vabanque.auth.UserNames;
import com.vabanque.board.BoardValidationException;
import com.vabanque.board.BoardValidator;
import com.vabanque.common.ErrorCode;
import com.vabanque.common.GameException;
import com.vabanque.engine.BoardDocument;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

/**
 * Category library: search, read, create (also from a board's category), update with conflict detection, delete.
 * The library is shared: every host finds all categories, but only the owner may change or delete one.
 */
@Service
@Transactional
public class CategoryLibraryService {

    /** The search returns at most this many categories (newest first); typing narrows it down. */
    static final int SEARCH_LIMIT = 100;

    private final LibraryCategoryRepository categories;
    private final UserNames userNames;
    private final Clock clock;

    public CategoryLibraryService(LibraryCategoryRepository categories, UserNames userNames, Clock clock) {
        this.categories = categories;
        this.userNames = userNames;
        this.clock = clock;
    }

    /** Categories whose title or description contains {@code query} (case-insensitive); all when blank. */
    @Transactional(readOnly = true)
    public List<CategoryDetails> search(UUID viewerId, String query) {
        String pattern = "%" + escapeLike(BoardValidator.text(query).toLowerCase(Locale.ROOT)) + "%";
        List<LibraryCategory> found = categories.search(pattern, PageRequest.of(0, SEARCH_LIMIT));
        Map<UUID, String> names = userNames.of(found.stream().map(LibraryCategory::getOwnerId).toList());
        return found.stream().map(c -> details(c, viewerId, names.get(c.getOwnerId()))).toList();
    }

    @Transactional(readOnly = true)
    public CategoryDetails get(UUID viewerId, UUID id) {
        LibraryCategory category = require(id);
        return details(category, viewerId, userNames.of(category.getOwnerId()));
    }

    public CategoryDetails create(UUID ownerId, CategoryDocument document) {
        CategoryDocument valid = normalize(document);
        LibraryCategory category = new LibraryCategory(ownerId, clock.instant());
        fill(category, valid);
        return details(categories.saveAndFlush(category), ownerId, userNames.of(ownerId));
    }

    public CategoryDetails update(UUID ownerId, UUID id, long expectedVersion, CategoryDocument document) {
        CategoryDocument valid = normalize(document);
        LibraryCategory category = requireOwn(ownerId, id);
        if (category.getVersion() != expectedVersion) {
            throw new GameException(ErrorCode.CONFLICT,
                    "Kategoria została w międzyczasie zmieniona (np. w innym oknie). Wczytaj ją ponownie.");
        }
        category.getQuestions().clear();
        // Delete the old rows first: otherwise the new ones would hit the (category, position) unique key.
        categories.flush();
        fill(category, valid);
        category.setUpdatedAt(clock.instant());
        return details(categories.saveAndFlush(category), ownerId, userNames.of(ownerId));
    }

    public void delete(UUID ownerId, UUID id) {
        categories.delete(requireOwn(ownerId, id));
    }

    /** Whether the owner has a category with exactly this title. */
    @Transactional(readOnly = true)
    public boolean hasTitle(UUID ownerId, String title) {
        return categories.existsByOwnerIdAndTitle(ownerId, title);
    }

    /**
     * Deletes other hosts' unchanged copies of {@code original}: same title and questions (the description
     * is not compared). Copies someone has edited stay.
     */
    public int deleteCopies(CategoryDocument original, UUID keepOwnerId) {
        CategoryDocument expected = normalize(original);
        List<LibraryCategory> copies = categories.findAllByTitle(expected.title()).stream()
                .filter(c -> !Objects.equals(c.getOwnerId(), keepOwnerId))
                .filter(c -> questions(c).equals(expected.questions()))
                .toList();
        categories.deleteAll(copies);
        return copies.size();
    }

    /** Categories from before host accounts go to the first registered host. */
    public int adoptOwnerless(UUID ownerId) {
        return categories.adoptOwnerless(ownerId);
    }

    /** Same rules as a board category (title, 1–5 questions, question texts), returns a trimmed copy. */
    static CategoryDocument normalize(CategoryDocument doc) {
        if (doc == null) {
            throw new BoardValidationException("Kategoria zawiera błędy (1).", List.of("Brak danych kategorii."));
        }
        List<String> errors = new ArrayList<>();
        String title = BoardValidator.text(doc.title());
        if (title.isEmpty() || title.length() > BoardValidator.MAX_CATEGORY_TITLE) {
            errors.add("Nazwa kategorii musi mieć od 1 do " + BoardValidator.MAX_CATEGORY_TITLE + " znaków.");
        }
        String description = BoardValidator.blankToNull(doc.description());
        if (description != null && description.length() > BoardValidator.MAX_DESCRIPTION) {
            errors.add("Opis może mieć najwyżej " + BoardValidator.MAX_DESCRIPTION + " znaków.");
        }
        if (doc.questions().isEmpty() || doc.questions().size() > BoardValidator.MAX_QUESTIONS) {
            errors.add("Kategoria musi mieć od 1 do " + BoardValidator.MAX_QUESTIONS + " pytań.");
        }
        List<CategoryDocument.Question> questions = new ArrayList<>();
        for (int i = 0; i < doc.questions().size(); i++) {
            CategoryDocument.Question q = doc.questions().get(i);
            BoardDocument.Question asBoard = q == null ? null
                    : new BoardDocument.Question(0, q.prompt(), q.answer(), q.mediaUrl(), q.alternatives());
            BoardDocument.Question valid = BoardValidator.question(asBoard, "Pytanie " + (i + 1), false, errors);
            questions.add(new CategoryDocument.Question(valid.prompt(), valid.answer(), valid.mediaUrl(),
                    valid.alternatives()));
        }
        if (!errors.isEmpty()) {
            throw new BoardValidationException("Kategoria zawiera błędy (" + errors.size() + ").", errors);
        }
        return new CategoryDocument(title, description, questions);
    }

    private static void fill(LibraryCategory category, CategoryDocument doc) {
        category.setTitle(doc.title());
        category.setDescription(doc.description());
        for (int i = 0; i < doc.questions().size(); i++) {
            category.getQuestions().add(new LibraryQuestion(category, i, doc.questions().get(i)));
        }
    }

    private LibraryCategory require(UUID id) {
        return categories.findById(id).orElseThrow(() ->
                new GameException(ErrorCode.CATEGORY_NOT_FOUND, "Nie ma takiej kategorii."));
    }

    private LibraryCategory requireOwn(UUID ownerId, UUID id) {
        LibraryCategory category = require(id);
        if (!Objects.equals(category.getOwnerId(), ownerId)) {
            throw new GameException(ErrorCode.NOT_OWNER,
                    "To kategoria innego hosta. Możesz jej używać i zrobić kopię, ale edytować może tylko jej autor.");
        }
        return category;
    }

    private static List<CategoryDocument.Question> questions(LibraryCategory c) {
        return c.getQuestions().stream().map(LibraryQuestion::toDocument).toList();
    }

    private static CategoryDetails details(LibraryCategory c, UUID viewerId, String ownerName) {
        return new CategoryDetails(c.getId(), c.getVersion(), c.getUpdatedAt(), ownerName,
                Objects.equals(c.getOwnerId(), viewerId),
                new CategoryDocument(c.getTitle(), c.getDescription(), questions(c)));
    }

    private static String escapeLike(String s) {
        return s.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
    }

    /**
     * @param version   pass it back with the next update (optimistic locking)
     * @param ownerName the owner's username (null for a category from before host accounts)
     * @param mine      whether the viewer owns the category (and may edit or delete it)
     */
    public record CategoryDetails(UUID id, long version, Instant updatedAt, String ownerName, boolean mine,
                                  CategoryDocument category) {
    }
}
