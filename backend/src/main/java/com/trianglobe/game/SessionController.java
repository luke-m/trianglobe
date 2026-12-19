package com.trianglobe.game;

import com.trianglobe.geography.Atlas;

import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RestController;

import io.swagger.v3.oas.annotations.Operation;
import jakarta.validation.Valid;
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
	private final GuessService guesses;
	private final ResultService results;
	private final Atlas atlas;

	SessionController(StartSessionService startSession, GuessService guesses, ResultService results, Atlas atlas) {
		this.atlas = atlas;
		this.startSession = startSession;
		this.guesses = guesses;
		this.results = results;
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
		return ResponseEntity.status(status).body(StartSessionResponse.from(started, atlas));
	}

	/**
	 * Submit a tap on the globe (spec 002). 200 with HIT or MISS. Someone
	 * else's session answers exactly like a missing one (404), so ids can't be
	 * probed. Invalid input is a 400 problem before anything is touched.
	 */
	@Operation(summary = "Submit a guess in your own session")
	@ApiResponse(responseCode = "200", description = "HIT (target name, rank, points) or MISS (a hint: the most specific area shared with an unfound target)",
			content = @Content(mediaType = "application/json", schema = @Schema(implementation = GuessResponse.class)))
	@ApiResponse(responseCode = "400", description = "Device id, session id or coordinates missing or invalid",
			content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
	@ApiResponse(responseCode = "404", description = "No such session for this player",
			content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
	@ApiResponse(responseCode = "409", description = "The session is already finished",
			content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
	@PostMapping("/api/sessions/{sessionId}/guesses")
	GuessResponse guess(
			@Parameter(description = "Anonymous player identity (M1), a UUID the client generates once")
			@RequestHeader(DEVICE_ID_HEADER) UUID deviceId,
			@PathVariable long sessionId,
			@Valid @RequestBody GuessRequest request) {
		return GuessResponse.from(guesses.guess(deviceId, sessionId, request.toPoint()), atlas);
	}

	/**
	 * The full reveal of a finished session (spec 002 AC 13–15): all targets,
	 * all guesses, the score breakdown. 409 while the session is running.
	 */
	@Operation(summary = "Get the end result of your own finished session")
	@ApiResponse(responseCode = "200", description = "All targets, all guesses and the score breakdown",
			content = @Content(mediaType = "application/json", schema = @Schema(implementation = ResultResponse.class)))
	@ApiResponse(responseCode = "400", description = "Device id or session id missing or invalid",
			content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
	@ApiResponse(responseCode = "404", description = "No such session for this player",
			content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
	@ApiResponse(responseCode = "409", description = "The session is not finished yet",
			content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
	@GetMapping("/api/sessions/{sessionId}/result")
	ResultResponse result(
			@Parameter(description = "Anonymous player identity (M1), a UUID the client generates once")
			@RequestHeader(DEVICE_ID_HEADER) UUID deviceId,
			@PathVariable long sessionId) {
		return ResultResponse.from(results.result(deviceId, sessionId), atlas);
	}

	@ExceptionHandler(SessionNotFoundException.class)
	ProblemDetail sessionNotFound() {
		// fixed text: nothing in the body may differ between "someone else's"
		// and "doesn't exist" (spec 002 AC 10)
		ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.NOT_FOUND, "No such session for this player.");
		problem.setTitle("Session not found");
		return problem;
	}

	@ExceptionHandler(SessionFinishedException.class)
	ProblemDetail sessionFinished() {
		ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT,
				"This session is finished; it accepts no further guesses.");
		problem.setTitle("Session finished");
		return problem;
	}

	@ExceptionHandler(SessionNotFinishedException.class)
	ProblemDetail sessionNotFinished() {
		ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT,
				"The result is available once the session is finished.");
		problem.setTitle("Session not finished");
		return problem;
	}

	@ExceptionHandler(NoPuzzleTodayException.class)
	ProblemDetail noPuzzleToday(NoPuzzleTodayException e) {
		ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.NOT_FOUND, e.getMessage());
		problem.setTitle("No puzzle today");
		return problem;
	}
}
