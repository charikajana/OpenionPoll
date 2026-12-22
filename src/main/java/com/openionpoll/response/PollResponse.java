package com.openionpoll.response;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.openionpoll.distribution.PollDistribution;
import com.openionpoll.poll.Poll;
import jakarta.persistence.*;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

@Entity
@Table(name = "poll_responses",
       uniqueConstraints = @UniqueConstraint(name = "uq_poll_response_dist", columnNames = {"poll_id", "distribution_id"}))
public class PollResponse {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @JsonIgnore
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "poll_id", nullable = false)
    private Poll poll;

    @JsonIgnore
    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "distribution_id", nullable = false)
    private PollDistribution distribution;

    @Column(name = "submitted_at", nullable = false, updatable = false)
    private LocalDateTime submittedAt = LocalDateTime.now();

    @OneToMany(mappedBy = "response", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<ResponseAnswer> answers = new ArrayList<>();

    public void addAnswer(ResponseAnswer answer) {
        answer.setResponse(this);
        this.answers.add(answer);
    }

    public Long getId() { return id; }
    public Poll getPoll() { return poll; }
    public void setPoll(Poll poll) { this.poll = poll; }
    public PollDistribution getDistribution() { return distribution; }
    public void setDistribution(PollDistribution distribution) { this.distribution = distribution; }
    public LocalDateTime getSubmittedAt() { return submittedAt; }
    public List<ResponseAnswer> getAnswers() { return answers; }
}
