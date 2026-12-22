package com.openionpoll.distribution;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import java.util.List;
import java.util.Optional;

public interface PollDistributionRepository extends JpaRepository<PollDistribution, Long> {

    Optional<PollDistribution> findByToken(String token);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT pd FROM PollDistribution pd JOIN FETCH pd.poll WHERE pd.token = :token")
    Optional<PollDistribution> findByTokenForUpdate(@Param("token") String token);

    boolean existsByPollIdAndContactId(Long pollId, Long contactId);

    @Query("SELECT pd FROM PollDistribution pd JOIN FETCH pd.contact WHERE pd.poll.id = :pollId ORDER BY pd.createdAt DESC")
    List<PollDistribution> findByPollIdOrderByCreatedAtDesc(@Param("pollId") Long pollId);

    Optional<PollDistribution> findFirstByDeliveryStatusAndRetryCountLessThanOrderByCreatedAtAsc(
            DeliveryStatus status, int maxRetries);

    Optional<PollDistribution> findFirstByContactPhoneE164AndDeliveryStatusAndHasVotedFalseOrderBySentAtDesc(
            String phoneE164, DeliveryStatus status);

    long countByPollId(Long pollId);

    long countByPollIdAndDeliveryStatus(Long pollId, DeliveryStatus status);

    long countByPollIdAndHasVotedTrue(Long pollId);
}
