package ru.spasalon.repository;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;
import ru.spasalon.model.*;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface OrderRepository extends JpaRepository<SpaOrder, Long> {
    List<SpaOrder> findByClientId(Long id);
    List<SpaOrder> findByMasterId(Long id);
    long countByMasterIdAndStatusIn(Long id, Collection<OrderStatus> statuses);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select o from SpaOrder o where o.id = :id")
    Optional<SpaOrder> lockById(@Param("id") Long id);
}
