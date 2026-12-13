package com.vabanque.auth;

import com.vabanque.board.BoardService;
import com.vabanque.library.CategoryLibraryService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/**
 * Content of a new host account. Boards and categories are shared, so a new account does not get its
 * own copies: it sees the sample boards of their owner ({@link SampleContent}). The first host takes
 * over boards and categories from before host accounts existed.
 */
@Component
public class StarterContent {

    private static final Logger log = LoggerFactory.getLogger(StarterContent.class);

    private final BoardService boards;
    private final CategoryLibraryService library;
    private final SampleContent samples;

    public StarterContent(BoardService boards, CategoryLibraryService library, SampleContent samples) {
        this.boards = boards;
        this.library = library;
        this.samples = samples;
    }

    /** Runs in the registration transaction. */
    void setUp(AppUser user) {
        int adoptedBoards = boards.adoptOwnerless(user.getId());
        int adoptedCategories = library.adoptOwnerless(user.getId());
        if (adoptedBoards + adoptedCategories > 0) {
            log.info("Host {} took over {} boards and {} categories from before host accounts",
                    user.getUsername(), adoptedBoards, adoptedCategories);
        }
        samples.installIfOwner(user);
    }
}
