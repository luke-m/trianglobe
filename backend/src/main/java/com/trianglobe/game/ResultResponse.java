package com.trianglobe.game;

import com.trianglobe.geography.Atlas;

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
	/** rightCountry: not found, but a miss landed in its country (spec 006 AC 19). */
	record TargetResponse(String name, int rank, double lat, double lng, boolean found, Integer foundByGuess,
			boolean rightCountry) {
	}

	record ScoreResponse(int targetsFound, int targetsInRightCountry, int unusedGuesses, int pointsForTargets,
			int pointsForRightCountry, int pointsForUnusedGuesses, int total) {
	}

	static ResultResponse from(ResultService.Result result, Atlas atlas) {
		Reveal reveal = result.reveal();
		ScoreBreakdown score = reveal.score();
		return new ResultResponse(
				result.sessionId(),
				result.questionText(),
				reveal.targets().stream()
						.map(t -> new TargetResponse(t.target().name(), t.target().rank(),
								t.target().location().lat(), t.target().location().lng(),
								t.isFound(), t.foundByGuess(), t.rightCountry()))
						.toList(),
				reveal.guesses().stream().map(guess -> PlayedGuessResponse.from(guess, atlas)).toList(),
				new ScoreResponse(score.targetsFound(), score.targetsInRightCountry(), score.unusedGuesses(),
						score.forTargets().points(), score.forRightCountry().points(),
						score.forUnusedGuesses().points(), score.total().points()));
	}
}
