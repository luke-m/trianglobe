package com.trianglobe.content;

/** Lifecycle of a puzzle (SPEC §6); only PUBLISHED puzzles can be played. */
enum PuzzleStatus {
	DRAFT, SCHEDULED, PUBLISHED
}
