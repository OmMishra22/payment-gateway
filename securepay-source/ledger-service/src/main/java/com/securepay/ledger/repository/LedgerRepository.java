package com.securepay.ledger.repository;

import com.securepay.ledger.model.LedgerEntry;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

@Repository
public interface LedgerRepository extends JpaRepository<LedgerEntry, Long> {
    List<LedgerEntry> findByUserId(Long userId);
    Optional<LedgerEntry> findByTransactionIdAndEntryTypeAndUserId(Long transactionId, String entryType, Long userId);

    @Query("select coalesce(sum(e.amount), 0) from LedgerEntry e where e.userId = :userId")
    BigDecimal calculateBalance(@Param("userId") Long userId);
}
