package com.seaandtea.repository;

import com.seaandtea.entity.User;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface UserRepository extends JpaRepository<User, Long> {

    Optional<User> findByEmail(String email);

    Optional<User> findByEmailIgnoreCase(String email);

    Optional<User> findByAuthProviderAndProviderSubject(String authProvider, String providerSubject);

    boolean existsByEmail(String email);

    @Query(
            value = """
                    SELECT u FROM User u
                    WHERE (:role IS NULL OR u.role = :role)
                      AND (:active IS NULL OR u.isActive = :active)
                      AND (
                            :applySearch = false
                            OR LOWER(u.firstName) LIKE :pattern ESCAPE '\\'
                            OR LOWER(u.lastName) LIKE :pattern ESCAPE '\\'
                            OR LOWER(CONCAT(COALESCE(u.firstName, ''), ' ', COALESCE(u.lastName, ''))) LIKE :pattern ESCAPE '\\'
                            OR LOWER(u.email) LIKE :pattern ESCAPE '\\'
                            OR (:idExact > 0 AND u.id = :idExact)
                      )
                    """,
            countQuery = """
                    SELECT COUNT(u) FROM User u
                    WHERE (:role IS NULL OR u.role = :role)
                      AND (:active IS NULL OR u.isActive = :active)
                      AND (
                            :applySearch = false
                            OR LOWER(u.firstName) LIKE :pattern ESCAPE '\\'
                            OR LOWER(u.lastName) LIKE :pattern ESCAPE '\\'
                            OR LOWER(CONCAT(COALESCE(u.firstName, ''), ' ', COALESCE(u.lastName, ''))) LIKE :pattern ESCAPE '\\'
                            OR LOWER(u.email) LIKE :pattern ESCAPE '\\'
                            OR (:idExact > 0 AND u.id = :idExact)
                      )
                    """)
    Page<User> findAllForAdmin(@Param("role") User.UserRole role,
                               @Param("active") Boolean active,
                               @Param("applySearch") boolean applySearch,
                               @Param("pattern") String pattern,
                               @Param("idExact") long idExact,
                               Pageable pageable);
}

