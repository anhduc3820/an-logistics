package vn.anlogistics.tms.dispatch.web;

import java.time.LocalDate;
import org.jspecify.annotations.Nullable;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import vn.anlogistics.tms.dispatch.application.DispatchBoardUseCase;
import vn.anlogistics.tms.shared.security.UseCaseEndpoint;

/** Màn hình điều phối (DSP-03). */
@RestController
@RequestMapping("/api/v1/dispatch-board")
class DispatchBoardController {

    private final DispatchBoardUseCase board;

    DispatchBoardController(DispatchBoardUseCase board) {
        this.board = board;
    }

    @GetMapping
    @UseCaseEndpoint(DispatchBoardUseCase.class)
    DispatchBoardUseCase.DispatchBoardView get(@RequestParam(required = false) @Nullable LocalDate date) {
        return board.handle(date);
    }
}
