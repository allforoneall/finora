package com.mark1.tax.account;

import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface AppUserRepository extends JpaRepository<AppUser, Long> {

    Optional<AppUser> findByUsername(String username);

    boolean existsByUsername(String username);

    boolean existsByEmail(String email);

    @Query("""
            select u from AppUser u
            where lower(u.username) like :term or lower(u.email) like :term or lower(u.name) like :term
            order by u.id
            """)
    List<AppUser> search(@Param("term") String term, Pageable page);
}
