package com.vabanque.room;

import com.vabanque.auth.HostPrincipal;
import com.vabanque.board.BoardService;
import com.vabanque.common.ErrorCode;
import com.vabanque.common.GameException;
import com.vabanque.engine.GameEngine;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

/** Room creation for a logged-in host, from any board (also another host's). Players join over STOMP without an account. */
@RestController
@RequestMapping("/api/rooms")
public class RoomController {

    private final RoomManager roomManager;
    private final BoardService boards;

    public RoomController(RoomManager roomManager, BoardService boards) {
        this.roomManager = roomManager;
        this.boards = boards;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public CreatedRoom create(@AuthenticationPrincipal HostPrincipal host, @RequestBody CreateRoomRequest request) {
        if (request.boardId() == null) {
            throw new GameException(ErrorCode.BAD_REQUEST, "Wybierz tablicę.");
        }
        GameSession room = roomManager.createRoom(boards.document(request.boardId()));
        return new CreatedRoom(room.roomId(), room.hostKey(), GameEngine.MAX_PLAYERS);
    }

    public record CreateRoomRequest(UUID boardId) {
    }

    /** @param hostKey secret the host sends with HOST_ATTACH to get host rights on a connection */
    public record CreatedRoom(String roomId, String hostKey, int maxPlayers) {
    }
}
