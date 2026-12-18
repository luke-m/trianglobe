package com.trianglobe.content;

import java.time.LocalDate;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

interface PuzzleRepository extends JpaRepository<PuzzleEntity, Long> {

	/** One query for puzzle and targets: the join fetch avoids a second round trip. */
	@Query("""
			select p from PuzzleEntity p
			left join fetch p.targets
			where p.date = :date and p.status = :status""")
	Optional<PuzzleEntity> findWithTargets(LocalDate date, PuzzleStatus status);

	@Query("""
			select p from PuzzleEntity p
			left join fetch p.targets
			where p.id = :id""")
	Optional<PuzzleEntity> findWithTargetsById(long id);

	boolean existsByDate(LocalDate date);
}
