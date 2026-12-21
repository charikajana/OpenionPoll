package com.openionpoll.audience;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import java.util.List;
import java.util.Optional;

public interface ContactRepository extends JpaRepository<Contact, Long> {
    Optional<Contact> findByPhoneE164(String phoneE164);

    List<Contact> findByActiveTrue();

    @Query("SELECT DISTINCT c FROM Contact c JOIN c.groups g WHERE c.active = true AND UPPER(g.code) IN :groupCodes")
    List<Contact> findActiveByGroupCodes(@Param("groupCodes") List<String> groupCodes);
}
