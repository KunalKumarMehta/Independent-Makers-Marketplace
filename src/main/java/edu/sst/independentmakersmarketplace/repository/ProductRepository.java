package edu.sst.independentmakersmarketplace.repository;

import edu.sst.independentmakersmarketplace.entity.Product;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface ProductRepository extends JpaRepository<Product, Long> {

    @Query("select distinct p from Product p join p.tags t where lower(t) = lower(:tag) order by p.id")
    List<Product> findDistinctByTag(@Param("tag") String tag);

    @Query("select p from Product p where p.owner.id = :ownerId order by p.id")
    List<Product> findByOwner_Id(@Param("ownerId") Long ownerId);

    /** For updates. Locks the row, so overlapping updates of one listing run one after the other. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<Product> findWithLockById(Long id);
}
