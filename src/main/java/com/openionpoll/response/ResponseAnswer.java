package com.openionpoll.response;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.openionpoll.poll.Question;
import com.openionpoll.poll.QuestionOption;
import jakarta.persistence.*;

@Entity
@Table(name = "response_answers")
public class ResponseAnswer {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @JsonIgnore
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "response_id", nullable = false)
    private PollResponse response;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "question_id", nullable = false)
    private Question question;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "option_id", nullable = false)
    private QuestionOption option;

    public Long getId() { return id; }
    public PollResponse getResponse() { return response; }
    public void setResponse(PollResponse response) { this.response = response; }
    public Question getQuestion() { return question; }
    public void setQuestion(Question question) { this.question = question; }
    public QuestionOption getOption() { return option; }
    public void setOption(QuestionOption option) { this.option = option; }
}
