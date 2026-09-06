package com.sualanchonete.api.repository;

import com.sualanchonete.api.domain.Reminder;
import com.sualanchonete.api.domain.ReminderStatus;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDateTime;
import java.util.List;

public interface ReminderRepository extends JpaRepository<Reminder, Long> {
    List<Reminder> findByStatusOrderByDueAtAsc(ReminderStatus status);
    List<Reminder> findByStatusAndDueAtBetweenOrderByDueAtAsc(ReminderStatus status, LocalDateTime start, LocalDateTime end);
    List<Reminder> findByStatusAndDueAtLessThanEqualOrderByDueAtAsc(ReminderStatus status, LocalDateTime end);
}
