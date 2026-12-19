package com.trianglobe.content;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;

/** Row mapping of the puzzle table (V1). Persistence only — no game rules. */
@Entity
@Table(name = "puzzle")
class PuzzleEntity {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@Column(name = "date", nullable = false, unique = true)
	private LocalDate date;

	@Column(name = "question_text", nullable = false)
	private String questionText;

	@Column(name = "source_note", nullable = false)
	private String sourceNote;

	@Column(name = "as_of_date", nullable = false)
	private LocalDate asOfDate;

	@Column(name = "bullseye_radius_km", nullable = false)
	private double bullseyeRadiusKm;

	@Enumerated(EnumType.STRING)
	@Column(name = "status", nullable = false, length = 16)
	private PuzzleStatus status;

	@OneToMany(mappedBy = "puzzle", cascade = CascadeType.PERSIST)
	@OrderBy("rank asc")
	private List<TargetEntity> targets = new ArrayList<>();

	protected PuzzleEntity() {
		// for JPA
	}

	PuzzleEntity(LocalDate date, String questionText, String sourceNote, LocalDate asOfDate,
			double bullseyeRadiusKm, PuzzleStatus status) {
		this.date = date;
		this.questionText = questionText;
		this.sourceNote = sourceNote;
		this.asOfDate = asOfDate;
		this.bullseyeRadiusKm = bullseyeRadiusKm;
		this.status = status;
	}

	void addTarget(String name, double lat, double lng, int rank, String countryCode) {
		targets.add(new TargetEntity(this, name, lat, lng, rank, countryCode));
	}

	Long id() {
		return id;
	}

	String questionText() {
		return questionText;
	}

	double bullseyeRadiusKm() {
		return bullseyeRadiusKm;
	}

	List<TargetEntity> targets() {
		return targets;
	}
}
