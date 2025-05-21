package bondarenko.write_master.model;
import jakarta.persistence.*;
import lombok.*;
import java.time.LocalDateTime;
@Data
@Entity
@Table(name = "appointments")
@NoArgsConstructor
@AllArgsConstructor
public class Appointment {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "client_name", nullable = false)
    private String clientName;

    @Column(name = "client_phone", length = 20, unique = true)
    private String clientPhone;

    @Column(name = "appointment_time", nullable = false)
    private LocalDateTime appointmentTime;
}