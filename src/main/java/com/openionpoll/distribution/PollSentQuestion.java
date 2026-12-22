package com.openionpoll.distribution;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.openionpoll.poll.Question;
import jakarta.persistence.*;
import java.time.LocalDateTime;

@Entity
@Table(name = "poll_sent_questions",
       uniqueConstraints = @UniqueConstraint(name = "uq_dist_question", columnNames = {"distribution_id", "question_id"}))
public class PollSentQuestion {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @JsonIgnore
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "distribution_id", nullable = false)
    private PollDistribution distribution;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "question_id", nullable = false)
    private Question question;

    @Column(name = "external_message_id", nullable = false, length = 160)
    private String externalMessageId;

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt = LocalDateTime.now();

    public Long getId() { return id; }
    public PollDistribution getDistribution() { return distribution; }
    public void setDistribution(PollDistribution distribution) { this.distribution = distribution; }
    public Question getQuestion() { return question; }
    public void setQuestion(Question question) { this.question = question; }
    public String getExternalMessageId() { return externalMessageId; }
    public void setExternalMessageId(String externalMessageId) { this.externalMessageId = externalMessageId; }
    public LocalDateTime getCreatedAt() { return createdAt; }
}
