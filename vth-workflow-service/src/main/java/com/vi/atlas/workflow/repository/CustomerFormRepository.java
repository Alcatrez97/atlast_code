package com.vi.atlas.workflow.repository;

import com.vi.atlas.workflow.entity.CustomerForm;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface CustomerFormRepository extends JpaRepository<CustomerForm, Long> {

    List<CustomerForm> findByGroupId(String groupId);

    @Query("SELECT cf FROM CustomerForm cf WHERE " +
           "(:status IS NULL OR :status = '' OR LOWER(cf.formStatus) LIKE LOWER(CONCAT('%', :status, '%'))) AND " +
           "(:circleIds IS NULL OR cf.circleId IN :circleIds) AND " +
           "(:search IS NULL OR :search = '' OR " +
           " CAST(cf.id as string) LIKE LOWER(CONCAT('%', :search, '%')) OR " +
           " LOWER(cf.formStatus) LIKE LOWER(CONCAT('%', :search, '%')))")
    Page<CustomerForm> findAllWithFilters(
            @Param("status") String status,
            @Param("search") String search,
            @Param("circleIds") java.util.List<Integer> circleIds,
            Pageable pageable);
}
