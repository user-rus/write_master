package bondarenko.write_master.service;

import bondarenko.write_master.model.Appointment;
import bondarenko.write_master.repository.AppointmentRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.stream.Collectors;

@Service
@Slf4j
@RequiredArgsConstructor
public class AppointmentService {

    private final AppointmentRepository appointmentRepository;

    public void createAppointment(String name, String phone, String appointmentDateTime) {
        try {
            // Валидация входных данных
            if (name == null || name.trim().isEmpty()) {
                throw new IllegalArgumentException("Имя клиента не может быть пустым");
            }
            if (phone == null || phone.trim().isEmpty()) {
                throw new IllegalArgumentException("Телефон клиента не может быть пустым");
            }

            LocalDateTime dateTime = LocalDateTime.parse(appointmentDateTime);

            // Проверка занятости времени
            if (isTimeSlotBooked(dateTime)) {
                throw new IllegalArgumentException("Это время уже занято");
            }

            Appointment appointment = new Appointment();
            appointment.setClientName(name.trim());
            appointment.setClientPhone(phone.trim());
            appointment.setAppointmentTime(dateTime);

            appointmentRepository.save(appointment);
            log.info("Запись успешно создана: {}", appointment);
        } catch (Exception e) {
            log.error("Ошибка при создании записи: {}", e.getMessage());
            throw e;
        }
    }

    public List<LocalTime> getBookedTimesForDate(LocalDate date) {
        return appointmentRepository.findByAppointmentTimeBetween(
                        date.atStartOfDay(),
                        date.atTime(LocalTime.MAX))
                .stream()
                .map(appointment -> appointment.getAppointmentTime().toLocalTime())
                .collect(Collectors.toList());
    }

    private boolean isTimeSlotBooked(LocalDateTime dateTime) {
        return appointmentRepository.existsByAppointmentTime(dateTime);
    }
    // добавляем для админа
    public List<Appointment> getAllAppointments() {
        return appointmentRepository.findAllByOrderByAppointmentTimeAsc();
    }

    public List<Appointment> getAppointmentsForPeriod(LocalDate startDate, LocalDate endDate) {
        LocalDateTime start = startDate.atStartOfDay();
        LocalDateTime end = endDate.atTime(LocalTime.MAX);
        return appointmentRepository.findByAppointmentTimeBetweenOrderByAppointmentTimeAsc(start, end);
    }

    public String formatAppointments(List<Appointment> appointments) {
        if (appointments.isEmpty()) {
            return "Нет записей на выбранный период";
        }

        DateTimeFormatter formatter = DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm");
        StringBuilder sb = new StringBuilder("📅 Список записей:\n\n");

        for (Appointment appointment : appointments) {
            sb.append(String.format(
                    "⏰ %s\n👤 %s\n📞 %s\n\n",
                    appointment.getAppointmentTime().format(formatter),
                    appointment.getClientName(),
                    appointment.getClientPhone()
            ));
        }
        return sb.toString();
    }
}