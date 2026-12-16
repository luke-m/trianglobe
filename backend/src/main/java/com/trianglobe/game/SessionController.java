package com.trianglobe.game;

import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RestController;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;

/** HTTP surface of the game (SPEC §7). Plumbing only — no game rules here. */
@RestController
class SessionController {

	/** M1 player identity; replaced by the JWT subject in M3. */
	static final String DEVICE_ID_HEADER = "X-Device-Id";

	private final StartSessionService startSession;

	SessionController(StartSessionService startSession) {
		this.startSession = startSession;
	}

	/**
	 * Start today's session, or get back the one already started (spec 001).
	 * 201 when this call created it, 200 when it already existed. A device id
	 * that is missing or not a UUID fails type conversion and becomes a 400
	 * problem+json before this method runs.
	 */
	@Operation(summary = "Start or resume today's session")
	@ApiResponse(responseCode = "201", description = "Session created by this call",
			content = @Content(mediaType = "application/json", schema = @Schema(implementation = StartSessionResponse.class)))
	@ApiResponse(responseCode = "200", description = "Today's session already existed; returned unchanged",
			content = @Content(mediaType = "application/json", schema = @Schema(implementation = StartSessionResponse.class)))
	@ApiResponse(responseCode = "400", description = "X-Device-Id missing or not a UUID",
			content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
	@ApiResponse(responseCode = "404", description = "No puzzle is scheduled for today",
			content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
	@PostMapping("/api/sessions")
	ResponseEntity<StartSessionResponse> start(
			@Parameter(description = "Anonymous player identity (M1), a UUID the client generates once")
			@RequestHeader(DEVICE_ID_HEADER) UUID deviceId) {
		StartSessionService.Started started = startSession.start(deviceId);
		HttpStatus status = started.created() ? HttpStatus.CREATED : HttpStatus.OK;
		return ResponseEntity.status(status).body(StartSessionResponse.from(started));
	}

	@ExceptionHandler(NoPuzzleTodayException.class)
	ProblemDetail noPuzzleToday(NoPuzzleTodayException e) {
		ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.NOT_FOUND, e.getMessage());
		problem.setTitle("No puzzle today");
		return problem;
	}
}
