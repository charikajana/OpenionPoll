package com.openionpoll.distribution;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

public interface PollSentQuestionRepository extends JpaRepository<PollSentQuestion, Long> {

    @Query("SELECT psq FROM PollSentQuestion psq JOIN FETCH psq.distribution d JOIN FETCH d.poll JOIN FETCH psq.question q WHERE psq.externalMessageId = :msgId")
    Optional<PollSentQuestion> findByExternalMessageId(@Param("msgId") String msgId);

    @Query("SELECT psq FROM PollSentQuestion psq JOIN FETCH psq.distribution d JOIN FETCH d.poll JOIN FETCH psq.question q WHERE psq.externalMessageId LIKE CONCAT('%', :suffix)")
    Optional<PollSentQuestion> findByExternalMessageIdSuffix(@Param("suffix") String suffix);

    @Query("""
        SELECT psq FROM PollSentQuestion psq
        JOIN FETCH psq.distribution d
        JOIN FETCH d.poll
        JOIN FETCH d.contact c
        JOIN FETCH psq.question q
        WHERE c.phoneE164 = :phoneE164
          AND q.questionText = :questionText
        ORDER BY psq.createdAt DESC
        """)
    Optional<PollSentQuestion> findLatestByPhoneAndQuestion(
            @Param("phoneE164") String phoneE164,
            @Param("questionText") String questionText);
}
