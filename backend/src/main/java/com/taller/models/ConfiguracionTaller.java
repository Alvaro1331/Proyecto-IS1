package com.taller.models;

import jakarta.persistence.*;

/**
 * Entidad Singleton con los parámetros globales de facturación y beneficio del taller.
 * - margenBeneficioPorcentaje: porcentaje de beneficio comercial del taller sobre (materiales + mano de obra), ej. 15.0%
 * - precioHoraManoObra: tarifa por hora de trabajo del mecánico en euros, ej. 35.0 €/h
 * - fondoInicial: capital base de tesorería del taller, ej. 2000.0 €
 */
@Entity
@Table(name = "configuracion_taller")
public class ConfiguracionTaller {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private Double margenBeneficioPorcentaje = 15.0;

    @Column(nullable = false)
    private Double precioHoraManoObra = 35.0;

    @Column(nullable = false)
    private Double fondoInicial = 2000.0;

    @Column(length = 120)
    private String diasApertura = "LUNES,MARTES,MIERCOLES,JUEVES,VIERNES";

    @Column(length = 2000)
    private String diasCerradosEspeciales = "";

    @Column
    private Boolean cerrarFestivosNacionales = true;

    public ConfiguracionTaller() {}

    public ConfiguracionTaller(Double margenBeneficioPorcentaje, Double precioHoraManoObra, Double fondoInicial) {
        this.margenBeneficioPorcentaje = margenBeneficioPorcentaje != null ? margenBeneficioPorcentaje : 15.0;
        this.precioHoraManoObra = precioHoraManoObra != null ? precioHoraManoObra : 35.0;
        this.fondoInicial = fondoInicial != null ? fondoInicial : 2000.0;
        this.diasApertura = "LUNES,MARTES,MIERCOLES,JUEVES,VIERNES";
        this.diasCerradosEspeciales = "";
        this.cerrarFestivosNacionales = true;
    }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public Double getMargenBeneficioPorcentaje() { return margenBeneficioPorcentaje; }
    public void setMargenBeneficioPorcentaje(Double margenBeneficioPorcentaje) { this.margenBeneficioPorcentaje = margenBeneficioPorcentaje; }

    public Double getPrecioHoraManoObra() { return precioHoraManoObra; }
    public void setPrecioHoraManoObra(Double precioHoraManoObra) { this.precioHoraManoObra = precioHoraManoObra; }

    public Double getFondoInicial() { return fondoInicial; }
    public void setFondoInicial(Double fondoInicial) { this.fondoInicial = fondoInicial; }

    public String getDiasApertura() {
        return (diasApertura == null || diasApertura.isBlank())
                ? "LUNES,MARTES,MIERCOLES,JUEVES,VIERNES"
                : diasApertura;
    }
    public void setDiasApertura(String diasApertura) { this.diasApertura = diasApertura; }

    public String getDiasCerradosEspeciales() {
        return diasCerradosEspeciales != null ? diasCerradosEspeciales : "";
    }
    public void setDiasCerradosEspeciales(String diasCerradosEspeciales) { this.diasCerradosEspeciales = diasCerradosEspeciales; }

    public Boolean getCerrarFestivosNacionales() {
        return cerrarFestivosNacionales != null ? cerrarFestivosNacionales : true;
    }
    public void setCerrarFestivosNacionales(Boolean cerrarFestivosNacionales) {
        this.cerrarFestivosNacionales = cerrarFestivosNacionales != null ? cerrarFestivosNacionales : true;
    }
}
