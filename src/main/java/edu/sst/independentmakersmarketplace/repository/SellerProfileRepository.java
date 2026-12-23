package edu.sst.independentmakersmarketplace.repository;

import edu.sst.independentmakersmarketplace.entity.SellerProfile;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

public interface SellerProfileRepository extends JpaRepository<SellerProfile, Long> {

    // Emails are stored in lower case, so the plain column matches and its unique index is used.
    // The derived query uses upper(), which treats i and the Turkish dotless i as equal.
    @Query("select p from SellerProfile p where p.email = lower(:email)")
    Optional<SellerProfile> findByEmailIgnoreCase(@Param("email") String email);

    /** For updates. Locks the row, so overlapping updates of one profile run one after the other. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<SellerProfile> findWithLockById(Long id);

    @Query(value = "select distinct p from SellerProfile p join p.tags t where lower(t) = lower(:tag)",
            countQuery = "select count(distinct p) from SellerProfile p join p.tags t where lower(t) = lower(:tag)")
    Page<SellerProfile> findDistinctByTag(@Param("tag") String tag, Pageable pageable);
}
