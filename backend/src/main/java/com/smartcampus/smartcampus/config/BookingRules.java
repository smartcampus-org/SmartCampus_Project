package com.smartcampus.smartcampus.config;

import com.smartcampus.smartcampus.entity.Booking;
import com.smartcampus.smartcampus.service.SettingsService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.util.function.LongSupplier;

/**
 * Décision D5 — Délais des demandes de réservation, et Sprint 5 — quotas (RM-PARAM).
 * <ul>
 *   <li>Une demande EN_ATTENTE expire {@code pendingMaxHours} après sa création
 *       ou {@code expireBeforeStartHours} avant le début du créneau, selon ce qui arrive en premier.</li>
 *   <li>Un étudiant doit faire sa demande au moins {@code studentMinNoticeHours} avant le début.</li>
 *   <li>Quotas : demandes en attente par étudiant, réservations à venir par utilisateur,
 *       durée maximale d'un créneau.</li>
 * </ul>
 * Sprint 5 : les valeurs sont lues à chaque appel dans {@link SettingsService}, donc l'Administrateur
 * les modifie sans redémarrage. Les valeurs par défaut restent dans {@code application.properties}
 * ({@code app.booking.*}, {@code app.quota.*}).
 */
@Component
public class BookingRules {

    private final LongSupplier pendingMaxHours;
    private final LongSupplier expireBeforeStartHours;
    private final LongSupplier studentMinNoticeHours;
    private final LongSupplier studentMaxPending;
    private final LongSupplier maxActiveBookings;
    private final LongSupplier maxBookingHours;

    @Autowired
    public BookingRules(SettingsService settings) {
        this(() -> settings.getLong(SettingKey.BOOKING_PENDING_MAX_HOURS),
             () -> settings.getLong(SettingKey.BOOKING_EXPIRE_BEFORE_START_HOURS),
             () -> settings.getLong(SettingKey.BOOKING_STUDENT_MIN_NOTICE_HOURS),
             () -> settings.getLong(SettingKey.QUOTA_STUDENT_MAX_PENDING),
             () -> settings.getLong(SettingKey.QUOTA_MAX_ACTIVE_BOOKINGS),
             () -> settings.getLong(SettingKey.QUOTA_MAX_BOOKING_HOURS));
    }

    /** Valeurs fixes (tests unitaires) ; quotas par défaut. */
    public BookingRules(long pendingMaxHours, long expireBeforeStartHours, long studentMinNoticeHours) {
        this(pendingMaxHours, expireBeforeStartHours, studentMinNoticeHours, 3, 10, 8);
    }

    /** Valeurs fixes (tests unitaires). */
    public BookingRules(long pendingMaxHours, long expireBeforeStartHours, long studentMinNoticeHours,
                        long studentMaxPending, long maxActiveBookings, long maxBookingHours) {
        this(() -> pendingMaxHours, () -> expireBeforeStartHours, () -> studentMinNoticeHours,
             () -> studentMaxPending, () -> maxActiveBookings, () -> maxBookingHours);
    }

    private BookingRules(LongSupplier pendingMaxHours, LongSupplier expireBeforeStartHours,
                         LongSupplier studentMinNoticeHours, LongSupplier studentMaxPending,
                         LongSupplier maxActiveBookings, LongSupplier maxBookingHours) {
        this.pendingMaxHours        = pendingMaxHours;
        this.expireBeforeStartHours = expireBeforeStartHours;
        this.studentMinNoticeHours  = studentMinNoticeHours;
        this.studentMaxPending      = studentMaxPending;
        this.maxActiveBookings      = maxActiveBookings;
        this.maxBookingHours        = maxBookingHours;
    }

    /** Valeurs par défaut validées (24 h, 2 h, 4 h ; quotas 3, 10, 8 h) — utile pour les tests unitaires. */
    public static BookingRules defaults() {
        return new BookingRules(24, 2, 4);
    }

    /** D5 — Instant où une demande EN_ATTENTE expire si personne ne l'a traitée. */
    public LocalDateTime pendingDeadline(Booking booking) {
        LocalDateTime created = booking.getCreatedAt() != null ? booking.getCreatedAt() : LocalDateTime.now();
        LocalDateTime byAge   = created.plusHours(getPendingMaxHours());
        LocalDateTime byStart = booking.getStartTime().minusHours(getExpireBeforeStartHours());
        return byAge.isBefore(byStart) ? byAge : byStart;
    }

    /** D5 — Début le plus tôt qu'un étudiant peut demander à partir de {@code now}. */
    public LocalDateTime earliestStudentStart(LocalDateTime now) {
        return now.plusHours(getStudentMinNoticeHours());
    }

    public long getPendingMaxHours()        { return pendingMaxHours.getAsLong(); }
    public long getExpireBeforeStartHours() { return expireBeforeStartHours.getAsLong(); }
    public long getStudentMinNoticeHours()  { return studentMinNoticeHours.getAsLong(); }
    public long getStudentMaxPending()      { return studentMaxPending.getAsLong(); }
    public long getMaxActiveBookings()      { return maxActiveBookings.getAsLong(); }
    public long getMaxBookingHours()        { return maxBookingHours.getAsLong(); }
}
