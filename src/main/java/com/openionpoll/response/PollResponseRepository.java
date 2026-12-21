package com.openionpoll.response;

import org.springframework.data.jpa.repository.JpaRepository;

public interface PollResponseRepository extends JpaRepository<PollResponse, Long> {
    long countByPollId(Long pollId);
}
