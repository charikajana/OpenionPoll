package com.openionpoll.audience;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Optional;

public interface AudienceGroupRepository extends JpaRepository<AudienceGroup, Long> {
    Optional<AudienceGroup> findByCodeIgnoreCase(String code);
}
