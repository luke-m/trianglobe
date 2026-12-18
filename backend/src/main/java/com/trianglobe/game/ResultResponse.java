package com.trianglobe.game;

import java.util.List;

import com.fasterxml.jackson.annotation.JsonInclude;

/**
 * The end reveal (spec 002 AC 13): every target with its coordinates, every
 * guess, the score breakdown. Only ever built from a Reveal, which the
 * aggregate hands out for finished sessions only.
 */
record ResultResponse(
		long sessionId,
		String questionText,
		List<TargetResponse> targets,
		List<PlayedGuessResponse> guesses,
		ScoreResponse score) {

	@JsonInclude(JsonInclude.Include.NON_NULL)
	record TargetResponse(String name, int rank, double lat, double lng, boolean found, Integer foundByGuess) {
	}

	record ScoreResponse(int targetsFound, int unusedGuesses, int pointsForTargets, int pointsForUnusedGuesses,
			int total) {
	}

	static ResultResponse from(ResultService.Result result) {
		Reveal reveal = result.reveal();
		ScoreBreakdown score = reveal.score();
		return new ResultResponse(
				result.sessionId(),
				result.questionText(),
				reveal.targets().stream()
						.map(t -> new TargetResponse(t.target().name(), t.target().rank(),
								t.target().location().lat(), t.target().location().lng(),
								t.isFound(), t.foundByGuess()))
						.toList(),
				reveal.guesses().stream().map(PlayedGuessResponse::from).toList(),
				new ScoreResponse(score.targetsFound(), score.unusedGuesses(),
						score.forTargets().points(), score.forUnusedGuesses().points(), score.total().points()));
	}
}
