package com.woorizip.infra.storage;

import java.time.Instant;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

interface StorageDeletionRepository extends JpaRepository<StorageDeletion, Long> {

	/** 시각이 된 작업 하나를 잠가서 가져온다. 서버가 여러 대여도 다른 서버가 잡은 행은 건너뛴다. */
	@Query(value = """
			SELECT * FROM storage_deletions
			WHERE run_after <= :now
			ORDER BY run_after, id
			LIMIT 1
			FOR UPDATE SKIP LOCKED""", nativeQuery = true)
	Optional<StorageDeletion> lockNextDue(@Param("now") Instant now);

}
