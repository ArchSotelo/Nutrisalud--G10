package pe.edu.cibertec.nutrisalud.entity;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.LocalDateTime;

@Entity
@Table(name = "evaluacion_salto_vertical")
public class EvaluacionSaltoVertical {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_salto")
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "id_trabajador", nullable = false)
    private Trabajador trabajador;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "id_usuario", nullable = false)
    private Usuario usuario;

    @Column(name = "fecha_evaluacion", nullable = false)
    private LocalDateTime fechaEvaluacion;

    @Column(name = "masa_kg", nullable = false, precision = 5, scale = 2)
    private BigDecimal masaKg;

    @Column(name = "alcance_pie_cm", nullable = false, precision = 5, scale = 2)
    private BigDecimal alcancePieCm;

    @Column(name = "alcance_salto_cm", nullable = false, precision = 5, scale = 2)
    private BigDecimal alcanceSaltoCm;

    @Column(name = "altura_salto_cm", nullable = false, precision = 5, scale = 2)
    private BigDecimal alturaSaltoCm;

    @Column(name = "indicador_rendimiento", nullable = false, precision = 9, scale = 2)
    private BigDecimal indicadorRendimiento;

    @Column(length = 1000)
    private String observaciones;

    protected EvaluacionSaltoVertical() {
    }

    public EvaluacionSaltoVertical(Trabajador trabajador, Usuario usuario, LocalDateTime fechaEvaluacion,
            BigDecimal masaKg, BigDecimal alcancePieCm, BigDecimal alcanceSaltoCm,
            BigDecimal alturaSaltoCm, BigDecimal indicadorRendimiento, String observaciones) {
        this.trabajador = trabajador;
        this.usuario = usuario;
        this.fechaEvaluacion = fechaEvaluacion;
        this.masaKg = masaKg;
        this.alcancePieCm = alcancePieCm;
        this.alcanceSaltoCm = alcanceSaltoCm;
        this.alturaSaltoCm = alturaSaltoCm;
        this.indicadorRendimiento = indicadorRendimiento;
        this.observaciones = observaciones;
    }

    public Long getId() {
        return id;
    }

    public Trabajador getTrabajador() {
        return trabajador;
    }

    public Usuario getUsuario() {
        return usuario;
    }

    public LocalDateTime getFechaEvaluacion() {
        return fechaEvaluacion;
    }

    public BigDecimal getMasaKg() {
        return masaKg;
    }

    public BigDecimal getAlcancePieCm() {
        return alcancePieCm;
    }

    public BigDecimal getAlcanceSaltoCm() {
        return alcanceSaltoCm;
    }

    public BigDecimal getAlturaSaltoCm() {
        return alturaSaltoCm;
    }

    public BigDecimal getIndicadorRendimiento() {
        return indicadorRendimiento;
    }

    public String getObservaciones() {
        return observaciones;
    }
}
