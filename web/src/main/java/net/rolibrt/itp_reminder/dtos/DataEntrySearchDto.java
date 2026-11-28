package net.rolibrt.itp_reminder.dtos;

import jakarta.persistence.criteria.Expression;
import jakarta.persistence.criteria.Predicate;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import net.rolibrt.itp_reminder.models.DataEntry;
import org.springframework.data.jpa.domain.Specification;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

@Getter
@Setter
@AllArgsConstructor
@NoArgsConstructor
public class DataEntrySearchDto {
    private String phone, tag, sortBy = "id", direction = "asc";
    /** Plate or phone, as in the search box of the new design. Spaces do not matter: "bh12klm" finds "BH 12 KLM". */
    private String query;
    /** "expiring" (inside the reminder window), "expired" or "valid"; empty for all. */
    private String status;
    private LocalDate fromDate, toDate;
    private Boolean reminded;
    private int page = 0, size = 50;

    public static final String EXPIRING = "expiring";
    public static final String EXPIRED = "expired";
    public static final String VALID = "valid";

    /**
     * @param today        the day the expiry status is measured from
     * @param reminderDays the reminder window: "expiring" means it expires within this many days
     */
    public static Specification<DataEntry> filter(DataEntrySearchDto dto, LocalDate today, int reminderDays) {
        return (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            if (dto.getQuery() != null && !dto.getQuery().isBlank()) {
                String text = "%" + dto.getQuery().replace(" ", "").toLowerCase() + "%";
                Expression<String> plate = cb.lower(cb.function("REPLACE", String.class, root.get("tag"), cb.literal(" "), cb.literal("")));
                Expression<String> phone = cb.function("REPLACE", String.class, root.get("phone"), cb.literal(" "), cb.literal(""));
                predicates.add(cb.or(cb.like(plate, text), cb.like(phone, text)));
            }
            Expression<LocalDate> expiry = root.get("expiryDate");
            LocalDate windowEnd = today.plusDays(reminderDays);
            if (EXPIRED.equals(dto.getStatus())) {
                predicates.add(cb.lessThan(expiry, today));
            } else if (EXPIRING.equals(dto.getStatus())) {
                predicates.add(cb.greaterThanOrEqualTo(expiry, today));
                predicates.add(cb.lessThan(expiry, windowEnd));
            } else if (VALID.equals(dto.getStatus())) {
                predicates.add(cb.greaterThanOrEqualTo(expiry, windowEnd));
            }
            if (dto.getPhone() != null && !dto.getPhone().isBlank()) {
                predicates.add(cb.like(cb.lower(root.get("phone")), "%" + dto.getPhone().toLowerCase() + "%"));
            }
            if (dto.getTag() != null && !dto.getTag().isBlank()) {
                predicates.add(cb.like(cb.lower(root.get("tag")), "%" + dto.getTag().toLowerCase() + "%"));
            }
            if (dto.getFromDate() != null) {
                predicates.add(cb.greaterThanOrEqualTo(root.get("date"), dto.getFromDate()));
            }
            if (dto.getToDate() != null) {
                predicates.add(cb.lessThanOrEqualTo(root.get("date"), dto.getToDate()));
            }
            if (dto.getReminded() != null) {
                predicates.add(cb.equal(root.get("reminded"), dto.getReminded()));
            }
            return cb.and(predicates.toArray(new Predicate[0]));
        };
    }
}
