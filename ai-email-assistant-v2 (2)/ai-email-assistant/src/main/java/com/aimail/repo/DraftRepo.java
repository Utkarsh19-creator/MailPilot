package com.aimail.repo;

import com.aimail.model.DraftReply;
import com.aimail.model.DraftStatus;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface DraftRepo extends JpaRepository<DraftReply, Long> {

    Optional<DraftReply> findByIdAndAccountId(Long id, Long accountId);

    Optional<DraftReply> findFirstByEmailIdAndStatusOrderByCreatedAtDesc(Long emailId, DraftStatus status);

    List<DraftReply> findByEmailIdAndStatus(Long emailId, DraftStatus status);

    List<DraftReply> findByAccountIdAndStatusOrderByCreatedAtDesc(Long accountId, DraftStatus status);

    long countByAccountIdAndStatus(Long accountId, DraftStatus status);

    void deleteByEmailId(Long emailId);
}
