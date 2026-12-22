package com.openionpoll.response;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import java.util.List;

public interface ResponseAnswerRepository extends JpaRepository<ResponseAnswer, Long> {

    interface OptionVoteCountProjection {
        Long getOptionId();
        Long getVoteCount();
    }

    @Query("""
        SELECT ra.option.id AS optionId, COUNT(DISTINCT ra.response.id) AS voteCount
        FROM ResponseAnswer ra
        JOIN ra.response pr
        WHERE pr.poll.id = :pollId
        GROUP BY ra.option.id
        """)
    List<OptionVoteCountProjection> countVotesByOption(@Param("pollId") Long pollId);

    @Query("""
        SELECT ra.option.id AS optionId, COUNT(DISTINCT ra.response.id) AS voteCount
        FROM ResponseAnswer ra
        JOIN ra.response pr
        JOIN pr.distribution pd
        JOIN pd.contact c
        JOIN c.groups g
        WHERE pr.poll.id = :pollId
          AND UPPER(g.code) = UPPER(:groupCode)
        GROUP BY ra.option.id
        """)
    List<OptionVoteCountProjection> countVotesByOptionAndGroup(
            @Param("pollId") Long pollId,
            @Param("groupCode") String groupCode);

    @Query("""
        SELECT UPPER(g.code) AS groupCode, COUNT(DISTINCT pd.id) AS invitedCount,
               SUM(CASE WHEN pd.hasVoted = true THEN 1 ELSE 0 END) AS votedCount
        FROM PollDistribution pd
        JOIN pd.contact c
        JOIN c.groups g
        WHERE pd.poll.id = :pollId
        GROUP BY UPPER(g.code)
        ORDER BY UPPER(g.code)
        """)
    List<GroupParticipationProjection> getGroupParticipation(@Param("pollId") Long pollId);

    interface GroupParticipationProjection {
        String getGroupCode();
        Long getInvitedCount();
        Long getVotedCount();
    }
}
