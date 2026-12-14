package com.devtalles.medassistant.repository;

import com.devtalles.medassistant.model.Appointment;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;

public interface AppointmentRepository extends JpaRepository<Appointment, Long> {

    //WHERE doctor_id IN (1, 3, 5) AND date = '2026-06-23' AND available = true
    List<Appointment> findByDoctorIdInAndDateAndAvailableTrue(
            List<Long> doctorIds, LocalDate date);
    //List<Long> doctorIds, LocalDate date, LocalTime startTime)
    List<Appointment> findByDoctorIdInAndDateAndStartTimeAndAvailableTrue(
            List<Long> doctorIds, LocalDate date, LocalTime startTime);

    long countByAvailableFalse();

    // Próximas citas reservadas, asc por fecha/hora (el nombre derivado parsea
    // OrderByDateStartTime como path anidado date.startTime y falla)
    @Query("SELECT a FROM Appointment a WHERE a.available = false AND a.date >= :from ORDER BY a.date, a.startTime")
    List<Appointment> findUpcomingReserved(LocalDate from, Pageable pageable);

    // Fechas con al menos 1 slot libre en la ventana [from, to]
    @Query("SELECT DISTINCT a.date FROM Appointment a WHERE a.available = true AND a.date >= :from AND a.date <= :to ORDER BY a.date")
    List<LocalDate> findAvailableDates(LocalDate from, LocalDate to);

    // Fechas con al menos 1 slot libre de los médicos indicados en la ventana [from, to]
    @Query("SELECT DISTINCT a.date FROM Appointment a WHERE a.doctorId IN :doctorIds AND a.available = true AND a.date >= :from AND a.date <= :to ORDER BY a.date")
    List<LocalDate> findAvailableDatesByDoctorIds(List<Long> doctorIds, LocalDate from, LocalDate to);

}