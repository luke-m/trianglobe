package com.trianglobe.content;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

/** Row mapping of the target table (V1): one hidden answer point of a puzzle. */
@Entity
@Table(name = "target")
class TargetEntity {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "puzzle_id", nullable = false)
	private PuzzleEntity puzzle;

	@Column(name = "name", nullable = false)
	private String name;

	@Column(name = "lat", nullable = false)
	private double lat;

	@Column(name = "lng", nullable = false)
	private double lng;

	@Column(name = "rank", nullable = false)
	private int rank;

	protected TargetEntity() {
		// for JPA
	}

	TargetEntity(PuzzleEntity puzzle, String name, double lat, double lng, int rank) {
		this.puzzle = puzzle;
		this.name = name;
		this.lat = lat;
		this.lng = lng;
		this.rank = rank;
	}

	PublishedPuzzle.Target toView() {
		return new PublishedPuzzle.Target(id, name, lat, lng, rank);
	}
}
