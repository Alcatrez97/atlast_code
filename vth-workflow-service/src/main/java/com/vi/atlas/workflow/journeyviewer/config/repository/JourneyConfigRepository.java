package com.vi.atlas.workflow.journeyviewer.config.repository;

import com.vi.atlas.workflow.journeyviewer.config.entity.JourneyConfigEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

@Repository
public interface JourneyConfigRepository extends JpaRepository<JourneyConfigEntity, Long> {

    Optional<JourneyConfigEntity> findByJourneyCode(String journeyCode);

    Optional<JourneyConfigEntity> findByJourneyCodeAndIsActiveTrue(String journeyCode);

    List<JourneyConfigEntity> findAllByOrderByUpdatedAtDesc();

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("UPDATE JourneyConfigEntity j SET j.journeyName = :journeyName, j.configJson = :configJson, " +
           "j.configVersion = j.configVersion + 1, j.isActive = :isActive, j.updatedBy = :updatedBy, j.updatedAt = :updatedAt " +
           "WHERE j.journeyCode = :journeyCode AND j.configVersion = :expectedVersion")
    int updateWithOptimisticVersion(
            @Param("journeyCode") String journeyCode,
            @Param("journeyName") String journeyName,
            @Param("configJson") String configJson,
            @Param("isActive") Boolean isActive,
            @Param("updatedBy") String updatedBy,
            @Param("updatedAt") LocalDateTime updatedAt,
            @Param("expectedVersion") Long expectedVersion);
}
