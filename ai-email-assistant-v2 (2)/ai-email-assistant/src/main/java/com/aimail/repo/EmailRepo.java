package com.aimail.repo;

import com.aimail.model.Category;
import com.aimail.model.EmailEntity;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

public interface EmailRepo extends JpaRepository<EmailEntity, Long> {

    boolean existsByAccountIdAndGmailId(Long accountId, String gmailId);

    Optional<EmailEntity> findByIdAndAccountId(Long id, Long accountId);

    List<EmailEntity> findByAccountIdAndTrashedTrueOrderByReceivedAtDesc(Long accountId);

    List<EmailEntity> findByAccountIdAndTrashedFalse(Long accountId);

    List<EmailEntity> findByAccountIdAndAutopayTrueAndTrashedFalseOrderByReceivedAtDesc(Long accountId);

    List<EmailEntity> findByAccountIdAndReceivedAtAfter(Long accountId, Instant after);

    long countByAccountId(Long accountId);

    long countByAccountIdAndCategory(Long accountId, Category category);

    long countByAccountIdAndTrashedTrue(Long accountId);

    /** pat is a lower-cased LIKE pattern such as "%netflix%" ("%" matches everything). */
    @Query("select e from EmailEntity e where e.accountId = :acc "
            + "and (lower(e.subject) like :pat or lower(e.sender) like :pat or lower(e.summary) like :pat) "
            + "order by e.receivedAt desc")
    Page<EmailEntity> searchAll(@Param("acc") Long acc, @Param("pat") String pat, Pageable pageable);

    @Query("select e from EmailEntity e where e.accountId = :acc and e.category = :cat "
            + "and (lower(e.subject) like :pat or lower(e.sender) like :pat or lower(e.summary) like :pat) "
            + "order by e.receivedAt desc")
    Page<EmailEntity> searchByCategory(@Param("acc") Long acc, @Param("cat") Category cat,
                                       @Param("pat") String pat, Pageable pageable);
}
