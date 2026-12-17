package com.ycyw.chatbot.chatbot.support.tools;

import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

import org.springframework.ai.tool.annotation.Tool;

import com.ycyw.chatbot.chatbot.reservation.Reservation;
import com.ycyw.chatbot.chatbot.reservation.ReservationRepository;

import lombok.Getter;

public class ReservationStatusTool {

    private static final DateTimeFormatter DATE_TIME_FORMATTER =
            DateTimeFormatter.ofPattern("EEEE d MMMM yyyy 'à' HH'h'mm", Locale.FRENCH);

    private final ReservationRepository reservationRepository;
    private final UUID accountId;

    @Getter
    private UUID resolvedAgencyId;

    @Getter
    private boolean reservationFound;

    public ReservationStatusTool(ReservationRepository reservationRepository, UUID accountId) {
        this.reservationRepository = reservationRepository;
        this.accountId = accountId;
    }

    @Tool(description = "Donne le statut, la date/heure de retrait (début) et la date/heure de "
            + "retour (fin) de la réservation en cours du compte connecté. "
            + "N'accepte aucun identifiant de réservation ou de compte : "
            + "l'outil travaille uniquement pour le compte authentifié de la session.")
    public String getCurrentReservationDetails() {
        List<Reservation> reservations = reservationRepository.findByAccountId(this.accountId);
        if (reservations.isEmpty()) {
            this.reservationFound = false;
            return "Aucune réservation en cours trouvée pour ce compte.";
        }
        Reservation reservation = reservations.getFirst();
        this.reservationFound = true;
        this.resolvedAgencyId = reservation.getAgency() != null ? reservation.getAgency().getId() : null;
        return "Réservation %s, statut : %s. Retrait prévu le %s. Retour prévu le %s.".formatted(
                reservation.getId(),
                reservation.getStatus(),
                DATE_TIME_FORMATTER.format(reservation.getStartDate()),
                DATE_TIME_FORMATTER.format(reservation.getEndDate()));
    }
}
