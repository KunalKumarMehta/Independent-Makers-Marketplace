package edu.sst.independentmakersmarketplace.repository;

import edu.sst.independentmakersmarketplace.entity.SellerProfile;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface SellerProfileRepository extends JpaRepository<SellerProfile, Long> {

    Optional<SellerProfile> findByEmailIgnoreCase(String email);

    /** For updates. Locks the row, so overlapping updates of one profile run one after the other. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<SellerProfile> findWithLockById(Long id);

    @Query("select distinct p from SellerProfile p join p.tags t where lower(t) = lower(:tag)")
    List<SellerProfile> findDistinctByTag(@Param("tag") String tag);
}
