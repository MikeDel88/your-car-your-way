package com.ycyw.chatbot.chatbot.support.tools;

import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.UUID;

import org.springframework.ai.tool.annotation.Tool;

import com.ycyw.chatbot.chatbot.catalog.Agency;
import com.ycyw.chatbot.chatbot.catalog.AgencyContact;
import com.ycyw.chatbot.chatbot.catalog.AgencyContactRepository;
import com.ycyw.chatbot.chatbot.reservation.Reservation;
import com.ycyw.chatbot.chatbot.reservation.ReservationRepository;

import lombok.Getter;

public class ReservationStatusTool {

    /**
     * Format ISO neutre (pas de nom de jour/mois localisé) : les données renvoyées par cet outil
     * sont des valeurs techniques brutes que le modèle doit reformuler lui-même dans la langue du
     * client (cf. prompt système), pas des phrases déjà rédigées dans une langue donnée.
     */
    private static final DateTimeFormatter DATE_TIME_FORMATTER = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm");

    private final ReservationRepository reservationRepository;
    private final AgencyContactRepository agencyContactRepository;
    private final UUID accountId;

    @Getter
    private UUID resolvedAgencyId;

    @Getter
    private boolean reservationFound;

    public ReservationStatusTool(ReservationRepository reservationRepository,
                                  AgencyContactRepository agencyContactRepository,
                                  UUID accountId) {
        this.reservationRepository = reservationRepository;
        this.agencyContactRepository = agencyContactRepository;
        this.accountId = accountId;
    }

    @Tool(description = "Donne le détail technique brut de la réservation en cours du compte connecté : "
            + "identifiant, code de statut, date/heure de retrait (début) et de retour (fin) au format ISO, "
            + "ainsi que l'agence concernée (nom, email, téléphone). "
            + "Ces valeurs sont des codes/formats techniques (ex. code de statut comme 'ongoing' ou "
            + "'confirmed', date ISO) : ils doivent être traduits et reformulés en langage naturel, "
            + "dans la langue du client, avant d'être présentés — jamais recopiés tels quels. "
            + "N'accepte aucun identifiant de réservation ou de compte : "
            + "l'outil travaille uniquement pour le compte authentifié de la session.")
    public String getCurrentReservationDetails() {
        List<Reservation> reservations = reservationRepository.findByAccountId(this.accountId);
        if (reservations.isEmpty()) {
            this.reservationFound = false;
            return "no_reservation_found";
        }
        Reservation reservation = reservations.getFirst();
        this.reservationFound = true;

        Agency agency = reservation.getAgency();
        this.resolvedAgencyId = agency != null ? agency.getId() : null;

        StringBuilder details = new StringBuilder(
                "reservation_id=%s, status_code=%s, pickup_datetime=%s, return_datetime=%s".formatted(
                        reservation.getId(),
                        reservation.getStatus(),
                        DATE_TIME_FORMATTER.format(reservation.getStartDate()),
                        DATE_TIME_FORMATTER.format(reservation.getEndDate())));

        if (agency != null) {
            details.append(", agency_name=%s".formatted(agency.getName()));
            agencyContactRepository.findById(agency.getId())
                    .ifPresent((AgencyContact contact) -> details.append(
                            ", agency_email=%s, agency_phone=%s".formatted(contact.getEmail(), contact.getPhone())));
        }

        return details.toString();
    }
}
