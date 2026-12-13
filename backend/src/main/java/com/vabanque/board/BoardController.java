package com.vabanque.board;

import com.vabanque.auth.HostPrincipal;
import com.vabanque.engine.BoardDocument;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

/**
 * Board editor API. The board content is the same JSON as the import/export format
 * ({@link BoardDocument}), so exporting is GET and importing is POST of that JSON.
 * Requires a logged-in host; every host sees all boards, only the owner may change or delete one.
 */
@RestController
@RequestMapping("/api/boards")
public class BoardController {

    private final BoardService boards;

    public BoardController(BoardService boards) {
        this.boards = boards;
    }

    @GetMapping
    public List<BoardService.BoardSummary> list(@AuthenticationPrincipal HostPrincipal host) {
        return boards.list(host.id());
    }

    @GetMapping("/{id}")
    public BoardService.BoardDetails get(@AuthenticationPrincipal HostPrincipal host, @PathVariable UUID id) {
        return boards.get(host.id(), id);
    }

    /** Create a board, also used to import an exported JSON file. */
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public BoardService.BoardDetails create(@AuthenticationPrincipal HostPrincipal host,
                                            @RequestBody BoardDocument board) {
        return boards.create(host.id(), board);
    }

    @PutMapping("/{id}")
    public BoardService.BoardDetails update(@AuthenticationPrincipal HostPrincipal host, @PathVariable UUID id,
                                            @RequestBody UpdateBoardRequest request) {
        return boards.update(host.id(), id, request.version(), request.board());
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@AuthenticationPrincipal HostPrincipal host, @PathVariable UUID id) {
        boards.delete(host.id(), id);
    }

    /** @param version the version returned when the board was loaded */
    public record UpdateBoardRequest(long version, BoardDocument board) {
    }
}
