package com.openionpoll.response;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Optional;

public interface PollResponseRepository extends JpaRepository<PollResponse, Long> {
    long countByPollId(Long pollId);
    Optional<PollResponse> findByDistributionId(Long distributionId);
}
