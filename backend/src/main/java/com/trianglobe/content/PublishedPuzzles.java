package com.trianglobe.content;

import java.time.LocalDate;
import java.util.Optional;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** The content package's public read side: which puzzle is playable on a given day. */
@Service
public class PublishedPuzzles {

	private final PuzzleRepository puzzles;

	PublishedPuzzles(PuzzleRepository puzzles) {
		this.puzzles = puzzles;
	}

	/** The PUBLISHED puzzle for that date; DRAFT and SCHEDULED puzzles don't exist to players. */
	@Transactional(readOnly = true)
	public Optional<PublishedPuzzle> forDate(LocalDate date) {
		return puzzles.findWithTargets(date, PuzzleStatus.PUBLISHED)
				.map(puzzle -> new PublishedPuzzle(
						puzzle.id(),
						puzzle.questionText(),
						puzzle.bullseyeRadiusKm(),
						puzzle.targets().stream().map(TargetEntity::toView).toList()));
	}
}
