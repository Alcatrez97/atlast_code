package com.vi.atlas.workflow.repository;

import com.vi.atlas.workflow.entity.PostpaidOnboardRedFamilyDtl;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;

@Repository
public interface PostpaidOnboardRedFamilyDtlRepository extends JpaRepository<PostpaidOnboardRedFamilyDtl, Long> {

    List<PostpaidOnboardRedFamilyDtl> findByCafId(Long cafId);

    List<PostpaidOnboardRedFamilyDtl> findByGroupId(String groupId);

    @Query("SELECT d FROM PostpaidOnboardRedFamilyDtl d WHERE d.cafId IN :cafIds " +
           "AND d.isActive = true AND (d.isDeleted IS NULL OR d.isDeleted = false)")
    List<PostpaidOnboardRedFamilyDtl> findActiveByCafIdIn(@Param("cafIds") Collection<Long> cafIds);

    @Query("SELECT COUNT(d) FROM PostpaidOnboardRedFamilyDtl d WHERE d.cafId IN :cafIds " +
           "AND d.isActive = true AND (d.isDeleted IS NULL OR d.isDeleted = false)")
    long countActiveByCafIdIn(@Param("cafIds") Collection<Long> cafIds);
}
