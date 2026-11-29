package net.rolibrt.itp_reminder.repositories;

import net.rolibrt.itp_reminder.dtos.VehicleCounts;
import net.rolibrt.itp_reminder.models.DataEntry;
import net.rolibrt.itp_reminder.models.WebUser;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.Set;

@Repository
public interface DataEntryRepository extends JpaRepository<DataEntry, Long>, JpaSpecificationExecutor<DataEntry> {
    List<DataEntry> findByCreatedBy(WebUser user);

    List<DataEntry> findByPhone(String phone);

    Optional<DataEntry> findByTag(String tag);

    /** The vehicles with these plates; the database compares them without case, as findByTag does. */
    List<DataEntry> findAllByTagIn(Collection<String> tags);

    // A native query that returns entities must also return the @Formula column (DataEntry.expiryDate).
    // An empty duration counts as 12 months, as in DataEntry.applyDefaultValues().
    // "today" comes from Java, as in countVehicles, so Home, its counts and the phone API agree also
    // when the database clock is in another time zone.
    @Query(value = "SELECT *, DATE_ADD(date, INTERVAL COALESCE(duration, 12) MONTH) AS expiryDate FROM data_entry " +
            "WHERE reminded = false AND " +
            "DATE_SUB(DATE_ADD(date, INTERVAL COALESCE(duration, 12) MONTH), INTERVAL :reminderDays DAY) <= :today",
            nativeQuery = true)
    List<DataEntry> findDue(@Param("reminderDays") int reminderDays, @Param("today") LocalDate today);

    /**
     * All counts for the Home cards in one pass over the table. Expiry = date + duration months, as in
     * DataEntry. "today" comes from Java, so the counts agree with the days-left pills, also when the
     * database clock is in another time zone.
     */
    @Query(value = "SELECT COUNT(*) AS total, " +
            "CAST(COALESCE(SUM(DATE_ADD(date, INTERVAL COALESCE(duration, 12) MONTH) < :today), 0) AS SIGNED) AS expired, " +
            "CAST(COALESCE(SUM(DATE_ADD(date, INTERVAL COALESCE(duration, 12) MONTH) BETWEEN :today " +
            "AND DATE_ADD(:today, INTERVAL 7 DAY)), 0) AS SIGNED) AS expiringThisWeek, " +
            "CAST(COALESCE(SUM(DATE_ADD(date, INTERVAL COALESCE(duration, 12) MONTH) BETWEEN :today " +
            "AND :windowEnd), 0) AS SIGNED) AS expiringSoon " +
            "FROM data_entry", nativeQuery = true)
    VehicleCounts countVehicles(@Param("today") LocalDate today, @Param("windowEnd") LocalDate windowEnd);

    @Modifying
    // Bulk update skips DataEntry.setReminded, so it sets remindedAt itself. Rows that already
    // have the new value are left alone, so a repeated call keeps the first reminder time.
    @Query("UPDATE DataEntry d SET d.reminded = :newValue, d.remindedAt = :remindedAt " +
            "WHERE d.id IN :ids AND d.reminded <> :newValue")
    int updateRemindedByIds(@Param("newValue") boolean newValue, @Param("remindedAt") Instant remindedAt,
                            @Param("ids") Set<Long> ids);
}